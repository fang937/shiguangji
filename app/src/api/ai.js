import { getBaseUrl } from '@/config';
import { getToken } from '@/utils/auth';
import { http } from '@/utils/request';

export const aiApi = {
  /** 仅解析不落库，低置信需用户确认 */
  parse: (text) => http.post('/ai/parse', { text }),
  /** 批量解析多条日程/待办（兼容旧版后端时由 multiScheduleParser 自动降级） */
  parseBatch: (text) =>
    http.post('/ai/parse-batch', { text }, { showError: false }),
  /** 解析并直接入库 */
  createTodo: (text) => http.post('/ai/todo', { text }),
  /** 上传音频文件至服务端 ASR 转文字（本地离线 SenseVoice / OpenAI 兼容接口） */
  speechToText: async (filePathOrBlob, fileName = 'voice.wav') => {
    const token = getToken();
    const url = `${getBaseUrl()}/ai/speech-to-text`;

    // #ifdef H5
    const fd = new FormData();
    fd.append('file', filePathOrBlob, fileName);
    const resp = await fetch(url, {
      method: 'POST',
      headers: token ? { satoken: token } : {},
      body: fd
    });
    const json = await resp.json().catch(() => ({}));
    if (resp.status === 200 && json.code === 200) {
      return json.data && json.data.text ? json.data.text : '';
    }
    throw new Error(json.message || '语音转写失败，请重试');
    // #endif

    // #ifndef H5
    return new Promise((resolve, reject) => {
      const rawPath = String(filePathOrBlob || '').trim();
      const uploadPath =
        rawPath && !rawPath.startsWith('file://') && rawPath.startsWith('/')
          ? `file://${rawPath}`
          : rawPath;
      uni.uploadFile({
        url,
        filePath: uploadPath,
        name: 'file',
        header: token ? { satoken: token } : {},
        timeout: 60000,
        sslVerify: false,
        success: (res) => {
          let body = {};
          try {
            body = typeof res.data === 'string' ? JSON.parse(res.data) : res.data || {};
          } catch (e) {
            body = {};
          }
          if (res.statusCode === 200 && body.code === 200) {
            resolve(body.data && body.data.text ? body.data.text : '');
            return;
          }
          reject(new Error(body.message || `语音转写失败 (${res.statusCode})`));
        },
        fail: (err) => {
          reject(new Error((err && err.errMsg) || '上传录音失败'));
        }
      });
    });
    // #endif
  }
};
