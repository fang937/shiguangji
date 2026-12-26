import { getBaseUrl } from '@/config';
import { getToken } from '@/utils/auth';

/**
 * 选择 PDF / 图片课表文档：
 * - H5：通过隐藏 <input type="file"> 选取
 * - Android APP：调用系统 SAF (ACTION_OPEN_DOCUMENT) 并将流拷贝到应用缓存目录，无需存储权限
 */
export function pickTimetableDocument() {
  // #ifdef H5
  return new Promise((resolve) => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = '.pdf,application/pdf,image/png,image/jpeg,image/webp,image/bmp';
    input.onchange = (e) => {
      const file = e.target && e.target.files && e.target.files[0];
      if (!file) {
        resolve(null);
        return;
      }
      resolve({ mode: 'h5', file, name: file.name || 'timetable.pdf' });
    };
    input.click();
  });
  // #endif

  // #ifdef APP-PLUS
  return new Promise((resolve, reject) => {
    try {
      const main = plus.android.runtimeMainActivity();
      const Intent = plus.android.importClass('android.content.Intent');
      const OpenableColumns = plus.android.importClass('android.provider.OpenableColumns');
      const File = plus.android.importClass('java.io.File');
      const FileOutputStream = plus.android.importClass('java.io.FileOutputStream');
      const Channels = plus.android.importClass('java.nio.channels.Channels');
      const ByteBuffer = plus.android.importClass('java.nio.ByteBuffer');
      const REQ_CODE = 41029;

      const intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
      intent.addCategory(Intent.CATEGORY_OPENABLE);
      try {
        intent.setType('*/*');
        intent.putExtra(Intent.EXTRA_MIME_TYPES, [
          'application/pdf',
          'image/jpeg',
          'image/png',
          'image/webp',
          'image/bmp'
        ]);
      } catch (mimeErr) {
        intent.setType('application/pdf');
      }

      const prevHandler = main.onActivityResult;
      main.onActivityResult = function (requestCode, resultCode, data) {
        if (requestCode !== REQ_CODE) {
          if (typeof prevHandler === 'function') {
            prevHandler.call(main, requestCode, resultCode, data);
          }
          return;
        }
        main.onActivityResult = prevHandler;
        if (resultCode !== -1 || !data) {
          resolve(null);
          return;
        }
        let inputStream = null;
        let outputStream = null;
        let inCh = null;
        let outCh = null;
        try {
          const uri = data.getData();
          if (!uri) {
            resolve(null);
            return;
          }
          const resolver = main.getContentResolver();
          const mime = resolver.getType(uri) || 'application/pdf';
          let displayName = mime.includes('pdf') ? 'timetable.pdf' : 'timetable.jpg';
          const cursor = resolver.query(uri, null, null, null, null);
          if (cursor) {
            if (cursor.moveToFirst()) {
              const nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
              if (nameIdx >= 0) {
                const n = cursor.getString(nameIdx);
                if (n) displayName = String(n);
              }
            }
            cursor.close();
          }
          const safeName = displayName.replace(/[^A-Za-z0-9._\-\u4e00-\u9fa5]/g, '_');
          const destFile = new File(main.getCacheDir(), `ocr_${Date.now()}_${safeName}`);
          inputStream = resolver.openInputStream(uri);
          outputStream = new FileOutputStream(destFile);
          inCh = Channels.newChannel(inputStream);
          outCh = outputStream.getChannel();
          const bb = ByteBuffer.allocate(8192);
          while (inCh.read(bb) !== -1) {
            bb.flip();
            while (bb.hasRemaining()) {
              outCh.write(bb);
            }
            bb.clear();
          }
          outputStream.flush();
          resolve({
            mode: 'app',
            filePath: 'file://' + destFile.getAbsolutePath(),
            name: displayName
          });
        } catch (err) {
          reject(err);
        } finally {
          try { if (inCh) inCh.close(); } catch (e) { /* ignore */ }
          try { if (outCh) outCh.close(); } catch (e) { /* ignore */ }
          try { if (outputStream) outputStream.close(); } catch (e) { /* ignore */ }
          try { if (inputStream) inputStream.close(); } catch (e) { /* ignore */ }
        }
      };
      main.startActivityForResult(intent, REQ_CODE);
    } catch (e) {
      reject(e);
    }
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

/** 上传已选中的 PDF / 图片到后端 PP-OCR 解析接口 */
export async function uploadForOcr(picked, extraForm = {}) {
  const token = getToken();
  const url = `${getBaseUrl()}/campus/ocr-parse`;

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
  const json = await resp.json();
  if (resp.status === 200 && json.code === 200) {
    return json.data;
  }
  const msg = json.message || 'PP-OCR 解析失败';
  uni.showToast({ title: msg, icon: 'none', duration: 3000 });
  throw new Error(msg);
  // #endif

  // #ifndef H5
  return new Promise((resolve, reject) => {
    uni.uploadFile({
      url,
      filePath: picked.filePath,
      name: 'file',
      header: token ? { satoken: token } : {},
      formData: extraForm,
      timeout: 120000,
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
        const msg = '上传识别失败，请检查网络连接';
        uni.showToast({ title: msg, icon: 'none', duration: 3000 });
        reject(err || new Error(msg));
      }
    });
  });
  // #endif
}
