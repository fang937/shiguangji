import { getBaseUrl } from '@/config';
import { getToken } from '@/utils/auth';

// #ifdef APP-PLUS
import { onNativeFileEvent, pickNativeFile } from '@/uni_modules/ss-native-speech';
// #endif

const MAX_UPLOAD_BYTES = 20 * 1024 * 1024;

// #ifdef APP-PLUS
let fileBridgeReady = false;
let pendingFilePick = null;

function ensureNativeFileBridge() {
  if (fileBridgeReady) return;
  try {
    onNativeFileEvent((rawJson) => {
      const pending = pendingFilePick;
      if (!pending) return;
      let evt = null;
      try {
        evt = typeof rawJson === 'string' ? JSON.parse(rawJson) : rawJson;
      } catch (e) {
        return;
      }
      if (!evt || !evt.type) return;
      if (evt.type === 'file_pick_done') {
        pendingFilePick = null;
        pending.resolve({
          mode: 'app',
          filePath: evt.filePath || '',
          name: evt.name || 'file',
          size: Number(evt.size || 0)
        });
      } else if (evt.type === 'file_pick_cancel') {
        pendingFilePick = null;
        pending.resolve(null);
      } else if (evt.type === 'file_pick_error') {
        pendingFilePick = null;
        pending.reject(new Error(evt.message || '文件选择失败'));
      }
    });
    fileBridgeReady = true;
  } catch (e) {
    fileBridgeReady = false;
  }
}

function pickNativeFileViaUts({
  mimeType = '*/*',
  extraMimeTypes = [],
  cachePrefix = 'pick',
  maxBytes = MAX_UPLOAD_BYTES
}) {
  return new Promise((resolve, reject) => {
    ensureNativeFileBridge();
    if (!fileBridgeReady) {
      reject(new Error('当前安装包不支持原生文件选择，请升级至最新版本'));
      return;
    }
    if (pendingFilePick) {
      pendingFilePick.resolve(null);
      pendingFilePick = null;
    }
    pendingFilePick = { resolve, reject };
    try {
      pickNativeFile(
        mimeType,
        Array.isArray(extraMimeTypes) ? extraMimeTypes.join(',') : '',
        cachePrefix,
        maxBytes
      );
    } catch (e) {
      pendingFilePick = null;
      reject(new Error((e && e.message) || '无法打开系统文件选择器'));
    }
  });
}
// #endif

// #ifdef H5
function pickFileInBrowser({ accept, defaultName, maxBytes = MAX_UPLOAD_BYTES }) {
  return new Promise((resolve, reject) => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = accept;
    input.style.position = 'fixed';
    input.style.left = '-9999px';
    input.style.top = '-9999px';
    input.style.opacity = '0';
    document.body.appendChild(input);

    let settled = false;
    const cleanup = () => {
      window.removeEventListener('focus', onWindowFocus);
      if (input.parentNode) {
        input.parentNode.removeChild(input);
      }
    };
    const finish = (val, err) => {
      if (settled) return;
      settled = true;
      cleanup();
      if (err) reject(err);
      else resolve(val);
    };
    const onWindowFocus = () => {
      setTimeout(() => {
        if (!settled && (!input.files || input.files.length === 0)) {
          finish(null, null);
        }
      }, 450);
    };

    input.addEventListener('cancel', () => finish(null, null));
    input.onchange = (e) => {
      const file = e.target && e.target.files && e.target.files[0];
      if (!file) {
        finish(null, null);
        return;
      }
      if (maxBytes > 0 && file.size > maxBytes) {
        const mb = Math.max(1, Math.round(maxBytes / (1024 * 1024)));
        finish(null, new Error(`文件过大，请选择不超过 ${mb}MB 的文件`));
        return;
      }
      finish(
        {
          mode: 'h5',
          file,
          name: file.name || defaultName,
          size: file.size || 0
        },
        null
      );
    };

    window.addEventListener('focus', onWindowFocus, { once: true });
    input.click();
  });
}
// #endif

/**
 * 选择 PDF / 图片课表文档：
 * - H5：通过隐藏 <input type="file"> 选取
 * - Android APP：通过纯原生 Kotlin/UTS SAF (ACTION_OPEN_DOCUMENT) 选取并后台拷贝至缓存目录，无需存储权限
 */
export function pickTimetableDocument() {
  // #ifdef H5
  return pickFileInBrowser({
    accept: '.pdf,application/pdf,image/png,image/jpeg,image/webp,image/bmp',
    defaultName: 'timetable.pdf',
    maxBytes: MAX_UPLOAD_BYTES
  });
  // #endif

  // #ifdef APP-PLUS
  return pickNativeFileViaUts({
    mimeType: '*/*',
    extraMimeTypes: [
      'application/pdf',
      'image/jpeg',
      'image/png',
      'image/webp',
      'image/bmp'
    ],
    cachePrefix: 'ocr',
    maxBytes: MAX_UPLOAD_BYTES
  });
  // #endif

  return Promise.resolve(null);
}

/**
 * 选择本地音频文件用于语音转文字（支持常见 WAV / MP3 / M4A / AAC / OGG / WebM / FLAC / AMR / MP4）
 */
export function pickAudioFile() {
  // #ifdef H5
  return pickFileInBrowser({
    accept: 'audio/*,.wav,.mp3,.m4a,.aac,.ogg,.opus,.webm,.flac,.amr,.mp4',
    defaultName: 'voice.wav',
    maxBytes: MAX_UPLOAD_BYTES
  });
  // #endif

  // #ifdef APP-PLUS
  return pickNativeFileViaUts({
    mimeType: '*/*',
    extraMimeTypes: [
      'audio/*',
      'audio/wav',
      'audio/x-wav',
      'audio/mpeg',
      'audio/mp4',
      'audio/x-m4a',
      'audio/aac',
      'audio/ogg',
      'audio/webm',
      'audio/flac',
      'audio/amr',
      'video/webm',
      'application/ogg'
    ],
    cachePrefix: 'asr',
    maxBytes: MAX_UPLOAD_BYTES
  });
  // #endif

  return Promise.resolve(null);
}

/** 拍照或从相册选择课表截图 */
export function pickTimetableImage() {
  return new Promise((resolve, reject) => {
    uni.chooseImage({
      count: 1,
      sizeType: ['compressed'],
      sourceType: ['album', 'camera'],
      success: (res) => {
        // #ifdef H5
        const f = res.tempFiles && res.tempFiles[0];
        if (!f) {
          resolve(null);
          return;
        }
        resolve({ mode: 'h5', file: f, name: f.name || 'timetable.jpg' });
        // #endif
        // #ifndef H5
        const p = res.tempFilePaths && res.tempFilePaths[0];
        if (!p) {
          resolve(null);
          return;
        }
        resolve({ mode: 'app', filePath: p, name: 'timetable.jpg' });
        // #endif
      },
      fail: (err) => {
        if (err && String(err.errMsg || '').includes('cancel')) {
          resolve(null);
        } else {
          reject(err);
        }
      }
    });
  });
}

function normalizeAppUploadPath(rawPath) {
  const p = String(rawPath || '').trim();
  if (!p) return '';
  if (p.startsWith('file://') || p.startsWith('_doc/') || p.startsWith('_downloads/') || p.startsWith('_www/')) {
    return p;
  }
  return p.startsWith('/') ? `file://${p}` : p;
}

/** 上传已选中的 PDF / 图片到后端 PP-OCR 解析接口 */
export async function uploadForOcr(picked, extraForm = {}) {
  const token = getToken();
  const url = `${getBaseUrl()}/campus/ocr-parse`;
  const formWithName = {
    ...extraForm,
    ...(picked && picked.name ? { originalFilename: picked.name } : {})
  };

  // #ifdef H5
  const fd = new FormData();
  fd.append('file', picked.file, picked.name || 'timetable.pdf');
  Object.keys(extraForm).forEach((k) => {
    if (extraForm[k] !== undefined && extraForm[k] !== null && extraForm[k] !== '') {
      fd.append(k, String(extraForm[k]));
    }
  });
  const resp = await fetch(url, {
    method: 'POST',
    headers: token ? { satoken: token } : {},
    body: fd
  });
  const json = await resp.json().catch(() => ({}));
  if (resp.status === 200 && json.code === 200) {
    return json.data;
  }
  const msg = json.message || `PP-OCR 解析失败 (${resp.status})`;
  uni.showToast({ title: msg, icon: 'none', duration: 3000 });
  throw new Error(msg);
  // #endif

  // #ifndef H5
  return new Promise((resolve, reject) => {
    const uploadPath = normalizeAppUploadPath(picked && picked.filePath);
    if (!uploadPath) {
      const msg = '未获取到有效的文件路径，请重新选择';
      uni.showToast({ title: msg, icon: 'none', duration: 3000 });
      reject(new Error(msg));
      return;
    }
    uni.uploadFile({
      url,
      filePath: uploadPath,
      name: 'file',
      header: token ? { satoken: token } : {},
      formData: formWithName,
      timeout: 150000,
      sslVerify: false,
      success: (res) => {
        let body = {};
        try {
          body = typeof res.data === 'string' ? JSON.parse(res.data) : res.data || {};
        } catch (e) {
          body = {};
        }
        if (res.statusCode === 200 && body.code === 200) {
          resolve(body.data);
          return;
        }
        const msg = body.message || `PP-OCR 识别失败 (${res.statusCode})`;
        uni.showToast({ title: msg, icon: 'none', duration: 3000 });
        reject(new Error(msg));
      },
      fail: (err) => {
        const msg = (err && err.errMsg)
          ? `上传识别失败：${err.errMsg}`
          : '上传识别失败，请检查网络连接';
        uni.showToast({ title: msg, icon: 'none', duration: 3000 });
        reject(err || new Error(msg));
      }
    });
  });
  // #endif
}
