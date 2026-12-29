/**
 * APP 自动更新引擎（支持 .wgt 增量热更新自动重启 + .apk 整包拉起安装）
 * - Android 端通过 plus.runtime.getProperty 读取真实运行态 versionCode，避免热更新后重复升级死循环；
 * - 支持冷启动静默检测、WebSocket 实时发版广播触发、以及「我的 → 检查更新」手动检测；
 * - 支持强制更新（不可取消）与可选更新（当次会话暂缓不反复打扰）。
 */
import { updateApi } from '@/api/update';
import { getServerOrigin } from '@/config';

const FALLBACK_VERSION_NAME = '1.3.9';
const FALLBACK_VERSION_CODE = 139;
const DISMISSED_CODE_KEY = 'ss_dismissed_update_code';

let checking = false;
let updating = false;
let lastAutoCheckAt = 0;
let cachedCheckResult = null;

function getDismissedCode() {
  try {
    return Number(uni.getStorageSync(DISMISSED_CODE_KEY) || 0);
  } catch (e) {
    return 0;
  }
}

function setDismissedCode(code) {
  try {
    uni.setStorageSync(DISMISSED_CODE_KEY, Number(code || 0));
  } catch (e) {
    // ignore
  }
}

/** 获取当前真实运行版本号与版本码 */
export function getCurrentAppVersion() {
  return new Promise((resolve) => {
    // #ifdef APP-PLUS
    try {
      if (typeof plus !== 'undefined' && plus.runtime) {
        plus.runtime.getProperty(plus.runtime.appid, (info) => {
          const code = Number((info && info.versionCode) || FALLBACK_VERSION_CODE);
          const name = String((info && info.version) || FALLBACK_VERSION_NAME);
          resolve({
            platform: plus.os && plus.os.name === 'iOS' ? 'ios' : 'android',
            versionName: name,
            versionCode: Number.isNaN(code) ? FALLBACK_VERSION_CODE : code
          });
        });
        return;
      }
    } catch (e) {
      // ignore
    }
    // #endif
    resolve({
      platform: 'android',
      versionName: FALLBACK_VERSION_NAME,
      versionCode: FALLBACK_VERSION_CODE
    });
  });
}

export function getCachedUpdateInfo() {
  return cachedCheckResult;
}

function resolveFullDownloadUrl(rawUrl) {
  if (!rawUrl) return '';
  if (/^https?:\/\//i.test(rawUrl)) return rawUrl;
  // #ifdef H5
  return rawUrl;
  // #endif
  // #ifndef H5
  return `${getServerOrigin()}${rawUrl.startsWith('/') ? '' : '/'}${rawUrl}`;
  // #endif
}

function formatBytes(bytes) {
  const n = Number(bytes || 0);
  if (n <= 0) return '';
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(0)} KB`;
  return `${(n / (1024 * 1024)).toFixed(1)} MB`;
}

/**
 * 检查新版本并按需弹窗引导或执行自动更新
 * @param {object} opts { manual?: boolean, silent?: boolean }
 */
export async function checkForUpdates(opts = {}) {
  const { manual = false, silent = false } = opts;
  if (checking || updating) return cachedCheckResult;
  checking = true;
  try {
    const current = await getCurrentAppVersion();
    const res = await updateApi.check(current.platform, current.versionCode);
    cachedCheckResult = { ...res, current };
    uni.$emit('app_update_state', cachedCheckResult);

    if (!res || !res.hasUpdate || !res.latest) {
      if (manual) {
        uni.showToast({
          title: `当前已是最新版本 v${current.versionName}`,
          icon: 'none'
        });
      }
      return cachedCheckResult;
    }

    const latest = res.latest;
    // H5 浏览器端不主动打断式弹窗，仅更新红点角标；用户手动点击「检查更新」时再展示下载引导
    let isH5 = false;
    // #ifdef H5
    isH5 = true;
    // #endif
    if (isH5 && !manual) {
      return cachedCheckResult;
    }
    if (!manual && !latest.forceUpdate && getDismissedCode() === Number(latest.versionCode || 0)) {
      return cachedCheckResult;
    }
    if (!silent || manual || latest.forceUpdate) {
      promptUpdate(latest, current, isH5);
    }
    return cachedCheckResult;
  } catch (e) {
    if (manual) {
      uni.showToast({ title: '检查更新失败，请稍后重试', icon: 'none' });
    }
    return null;
  } finally {
    checking = false;
  }
}

/** 切回前台时的节流检查（默认间隔 20 秒），确保 Web 端刚发新包回到 APP 立即弹窗提示 */
export function checkForUpdatesThrottled() {
  const now = Date.now();
  if (now - lastAutoCheckAt < 20000) return;
  lastAutoCheckAt = now;
  checkForUpdates({ manual: false });
}

/** 收到后端 WebSocket 实时发版广播时自动比对版本并触发更新提示 */
export async function handleAppUpdateBroadcast(releaseData) {
  if (!releaseData || !releaseData.versionCode) return;
  const current = await getCurrentAppVersion();
  if (Number(releaseData.versionCode) <= current.versionCode) return;
  cachedCheckResult = { hasUpdate: true, latest: releaseData, current };
  uni.$emit('app_update_state', cachedCheckResult);
  // #ifdef APP-PLUS
  if (!updating) {
    promptUpdate(releaseData, current, false);
  }
  // #endif
}

function promptUpdate(latest, current, isH5 = false) {
  const sizeText = formatBytes(latest.fileSize);
  const modeText = isH5
    ? latest.pkgType === 'apk'
      ? 'Android 整包下载'
      : 'Android 增量热更新包'
    : latest.pkgType === 'wgt'
      ? '增量热更新（下载后自动重启生效）'
      : '整包安装更新';
  const notes = latest.releaseNotes || '优化体验与性能稳定性';
  const content = `当前版本：v${current.versionName}\n最新版本：v${latest.versionName}${sizeText ? `（${sizeText}）` : ''}\n更新方式：${modeText}\n\n更新内容：\n${notes}`;

  uni.showModal({
    title: latest.forceUpdate && !isH5 ? '重要版本更新' : '发现新版本',
    content,
    showCancel: isH5 || !latest.forceUpdate,
    confirmText: isH5 ? '下载更新包' : '立即更新',
    confirmColor: '#06c755',
    cancelText: '暂不更新',
    success: (res) => {
      if (res.confirm) {
        downloadAndInstall(latest);
      } else if (!latest.forceUpdate) {
        setDismissedCode(latest.versionCode);
      }
    }
  });
}

function downloadAndInstall(latest) {
  const url = resolveFullDownloadUrl(latest.downloadUrl);
  if (!url) {
    uni.showToast({ title: '更新包下载地址无效', icon: 'none' });
    return;
  }

  // #ifdef H5
  if (typeof window !== 'undefined') {
    window.open(url, '_blank');
    uni.showToast({ title: '已开始下载最新安装包', icon: 'none' });
  }
  return;
  // #endif

  // #ifdef APP-PLUS
  if (updating) return;
  updating = true;
  uni.showLoading({ title: '正在下载更新包 0%', mask: true });

  const task = uni.downloadFile({
    url,
    timeout: 180000,
    success: (dl) => {
      uni.hideLoading();
      if (dl.statusCode !== 200 || !dl.tempFilePath) {
        updating = false;
        uni.showToast({ title: `下载失败（${dl.statusCode}）`, icon: 'none' });
        return;
      }
      installPackage(dl.tempFilePath, latest);
    },
    fail: () => {
      uni.hideLoading();
      updating = false;
      uni.showToast({ title: '下载更新包失败，请检查网络', icon: 'none' });
    }
  });

  if (task && typeof task.onProgressUpdate === 'function') {
    let lastPct = -1;
    task.onProgressUpdate((p) => {
      const pct = Number((p && p.progress) || 0);
      if (pct !== lastPct && (pct % 5 === 0 || pct === 100)) {
        lastPct = pct;
        uni.showLoading({ title: `正在下载更新包 ${pct}%`, mask: true });
      }
    });
  }
  // #endif
}

function installPackage(tempFilePath, latest) {
  // #ifdef APP-PLUS
  const isWgt = latest.pkgType === 'wgt';
  uni.showLoading({ title: isWgt ? '正在自动安装更新...' : '正在拉起安装器...', mask: true });
  plus.runtime.install(
    tempFilePath,
    { force: isWgt },
    () => {
      uni.hideLoading();
      updating = false;
      if (isWgt) {
        uni.showModal({
          title: '更新已完成',
          content: `已成功升级至 v${latest.versionName}，点击确定立即重启生效`,
          showCancel: false,
          confirmText: '立即重启',
          success: () => {
            plus.runtime.restart();
          }
        });
      }
    },
    (err) => {
      uni.hideLoading();
      updating = false;
      uni.showToast({
        title: `安装失败：${(err && err.message) || '请重试'}`,
        icon: 'none'
      });
    }
  );
  // #endif
}
