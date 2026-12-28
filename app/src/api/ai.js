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
  /** 上传音频文件至服务端 ASR 转文字（Tier 3 兜底） */
  speechToText: async (filePathOrBlob, fileName = 'voice.mp3') => {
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
    throw new Error(json.message || '服务端暂未配置云端语音转写密钥');
    // #endif

    // #ifndef H5
    return new Promise((resolve, reject) => {
      uni.uploadFile({
        url,
        filePath: filePathOrBlob,
        name: 'file',
        header: token ? { satoken: token } : {},
        timeout: 45000,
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
          reject(new Error(body.message || `云端语音转写不可用 (${res.statusCode})`));
        },
        fail: (err) => {
          reject(new Error((err && err.errMsg) || '上传录音失败'));
        }
      });
    });
    // #endif
  }
};
