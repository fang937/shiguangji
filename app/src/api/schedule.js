import { http } from '@/utils/request';

export const scheduleApi = {
  create: (data) => http.post('/schedule', data),
  /** 批量导入日历行程（手机系统日历 / .ics 解析结果，服务端自动去重） */
  batchImport: (items) => http.post('/schedule/import', { items }),
  /** 直接提交 .ics 文本解析并批量导入 */
  importIcs: (content) => http.post('/schedule/import-ics', { content }),
  list: (query) => http.get('/schedule', query),
  get: (id) => http.get(`/schedule/${id}`),
  update: (id, data) => http.put(`/schedule/${id}`, data),
  remove: (id) => http.del(`/schedule/${id}`),
  complete: (id) => http.post(`/schedule/${id}/complete`),
  cancel: (id) => http.post(`/schedule/${id}/cancel`),
  /** AI 排程建议（不落库） */
  plan: (date) => http.post('/schedule/plan', { date }),
  /** 用户确认后批量落库 */
  confirm: (items) => http.post('/schedule/confirm', items),
  /** 冲突改期方案 */
  conflicts: (id) => http.get(`/schedule/${id}/conflicts`),
  /** 通勤时长预估（直线距离兜底） */
  commute: (fromLng, fromLat, toLng, toLat) =>
    http.get('/schedule/commute', { fromLng, fromLat, toLng, toLat }),
  /** 按通勤时长给出前置提醒建议 */
  commuteSuggestion: (id, fromLng, fromLat) =>
    http.get(`/schedule/${id}/commute`, { fromLng, fromLat })
};
