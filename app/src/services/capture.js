/**
 * 通知抓取链路：细粒度应用授权 -> 读取通知 -> 留痕上报 -> AI 解析 -> 自动入库 / 低置信确认
 *
 * 权限模型（隐私优先）：
 * - 默认不读取任何应用，必须逐一开启；
 * - 授权状态保存在本机（App 端可迁移到 SQLite，H5 使用 storage）；
 * - 每次读取都会上报留痕（仅应用名 + 标题 + 60 字摘要），用户可自查与一键清空。
 */
import { aiApi } from '@/api/ai';
import { notificationApi } from '@/api/notification';
import { getToken, getUser } from '@/utils/auth';
import { useNotification } from '@/services/notification';

const APPS_KEY = 'ss_capture_apps';
const LOGS_KEY = 'ss_capture_logs';
// Never reuse a legacy demo switch as consent for real notifications.
const RUNNING_KEY = 'ss_capture_consent_v2';
const owner = () => getToken() && String(getUser()?.id || '');
const scoped = (key) => key + ':' + owner();
const LOG_LIMIT = 100;

/** 可授权的应用清单（内置学习通/雨课堂/智慧树/教务与主流办公沟通应用） */
export const CAPTURE_APPS = [
  { pkg: 'com.chaoxing.mobile', name: '超星学习通' },
  { pkg: 'com.xuetangx.ykt', name: '雨课堂' },
  { pkg: 'com.able.wisdomtree', name: '智慧树' },
  { pkg: 'com.jmu.jwc', name: '教务系统' },
  { pkg: 'com.tencent.mm', name: '微信' },
  { pkg: 'com.alibaba.android.dingtalk', name: '钉钉' },
  { pkg: 'com.android.mms', name: '短信' }
];



function readMap() {
  return uni.getStorageSync(scoped(APPS_KEY)) || {};
}

/** 读取授权列表，附带开启状态（默认全部关闭） */
export function listApps() {
  const map = readMap();
  return CAPTURE_APPS.map((app) => ({
    ...app,
    enabled: map[app.pkg] === true
  }));
}

export function setAppEnabled(pkg, enabled) {
  const map = readMap();
  map[pkg] = !!enabled;
  uni.setStorageSync(scoped(APPS_KEY), map);
  resumeCapture();
}

/** 一键撤回全部抓取授权 */
export function revokeAll() {
  uni.setStorageSync(scoped(APPS_KEY), {});
  resumeCapture();
}

export function isAllowed(pkg) {
  return readMap()[pkg] === true;
}

export function enabledCount() {
  return listApps().filter((a) => a.enabled).length;
}

export function getLogs() {
  return uni.getStorageSync(scoped(LOGS_KEY)) || [];
}

export function isRunning() {
  return !!owner() && uni.getStorageSync(scoped(RUNNING_KEY)) === true && useNotification().isRunning();
}

function pushLog(record) {
  const logs = getLogs();
  logs.unshift(record);
  uni.setStorageSync(scoped(LOGS_KEY), logs.slice(0, LOG_LIMIT));
  uni.$emit('capture_log', record);
}

/** 一键清空：本地记录 + 云端留痕 */
export async function clearLogs() {
  uni.removeStorageSync(scoped(LOGS_KEY));
  try {
    await notificationApi.clear();
  } catch (e) {
    // 云端清空失败不影响本地清理，下次联网可再试
  }
}

function appNameOf(pkg) {
  const app = CAPTURE_APPS.find((item) => item.pkg === pkg);
  return app ? app.name : pkg;
}

async function handleNotice(notice) {
  if (!isRunning() || !isAllowed(notice.pkg)) return;
  const appName = appNameOf(notice.pkg);
  // 通知标题多为“课程通知/会议提醒”这类前缀，交给 AI 的文本以正文为主
  const text = notice.content || notice.title || '';
  const time = Date.now();
  const account = owner();

  pushLog({
    pkg: notice.pkg,
    appName,
    title: notice.title || '',
    content: notice.content || '',
    time
  });

  // 留痕上报（失败不阻塞主流程）
  notificationApi.report({
    packageName: notice.pkg,
    appName,
    title: notice.title,
    snippet: (notice.content || '').slice(0, 60)
  }).catch(() => {});

  uni.$emit('notification', notice);

  try {
    const parsed = await aiApi.parse(text);
    if (!parsed?.title || owner() !== account || !isRunning() || !isAllowed(notice.pkg)) return;
    if (parsed.confidence === 1) {
      await aiApi.createTodo(text);
      uni.showToast({
        title: `已自动生成待办：${parsed.title}`,
        icon: 'none',
        duration: 2500
      });
      uni.$emit('todo_created');
    } else {
      // 低置信度：弹窗预览，用户确认后再入库，不打断主线程
      uni.showModal({
        title: '识别到可能的待办',
        content: `${parsed.title}\n时间：${parsed.startTime || '未识别'}\n地点：${parsed.location || '未识别'}`,
        confirmText: '加入待办',
        cancelText: '忽略',
        success: async (res) => {
          if (res.confirm && owner() === account && isRunning() && isAllowed(notice.pkg)) {
            await aiApi.createTodo(text);
            uni.showToast({ title: '已加入待办', icon: 'success' });
            uni.$emit('todo_created');
          }
        }
      });
    }
  } catch (e) {
    // 解析失败静默降级，用户可在 AI 解析页手动处理
  }
}

function connect() {
  const account = owner();
  if (!account) return false;
  const packages = listApps().filter((app) => app.enabled).map((app) => app.pkg);
  return useNotification().start((notice) => {
    if (owner() === account) handleNotice(notice);
  }, packages);
}

export function startCapture() {
  const ok = connect();
  if (owner()) uni.setStorageSync(scoped(RUNNING_KEY), ok);
  return ok;
}

export function resumeCapture() {
  if (!owner() || uni.getStorageSync(scoped(RUNNING_KEY)) !== true) {
    useNotification().stop();
    return false;
  }
  return connect();
}

export function stopCapture() {
  useNotification().stop();
  if (owner()) uni.removeStorageSync(scoped(RUNNING_KEY));
}

/** 手动模拟一条通知（H5 联调 / 演示降级） */
export function simulateNotice() {
  if (enabledCount() === 0) {
    uni.showToast({ title: '请先在抓取授权中开启至少一个应用', icon: 'none' });
    return false;
  }
  // 模拟通知按已授权的应用轮换，避免用户开启某应用后仍无反馈
  useNotification().simulate(
    CAPTURE_APPS.filter((a) => isAllowed(a.pkg)).map((a) => a.pkg)
  );
  return true;
}
