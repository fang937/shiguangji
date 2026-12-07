import { http } from '@/utils/request';

export const notificationApi = {
  /** 上报一次跨应用通知读取（仅记录读取行为，不上传原文全文） */
  report: (data) => http.post('/notification/read', data, { showError: false }),
  /** 本人通知读取记录（自查） */
  records: (limit = 30) =>
    http.get('/notification/records', { limit }, { showError: false }),
  /** 一键清空历史抓取记录 */
  clear: () => http.del('/notification/records')
};
