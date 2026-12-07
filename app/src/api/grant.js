import { http } from '@/utils/request';

export const grantApi = {
  /** 授权：level 1=忙闲掩码 2=完整行程；durationHours 空=长期 */
  grant: (data) => http.post('/grant', data),
  revoke: (id) => http.del(`/grant/${id}`),
  outgoing: () => http.get('/grant/outgoing'),
  incoming: () => http.get('/grant/incoming'),
  /** 好友忙闲（授权1即可，masked=true 时无标题地点） */
  busy: (userId, date) => http.get(`/grant/busy/${userId}`, { date }),
  /** 好友完整行程（需授权2） */
  schedules: (userId, date) => http.get(`/grant/schedules/${userId}`, { date })
};
