import { http } from '@/utils/request';

export const friendApi = {
  request: (friendId) => http.post(`/friend/request?friendId=${friendId}`),
  requestByPhone: (phone) =>
    http.post(`/friend/request?phone=${encodeURIComponent(phone)}`),
  /** 手机通讯录批量匹配已注册好友 */
  matchContacts: (contacts) => http.post('/friend/contacts/match', { contacts }),
  /** 按 ID / 手机号 / 昵称搜索用户 */
  search: (keyword) => http.get('/friend/search', { keyword }),
  accept: (id) => http.post(`/friend/${id}/accept`),
  reject: (id) => http.post(`/friend/${id}/reject`),
  remove: (id) => http.del(`/friend/${id}`),
  list: () => http.get('/friend/list'),
  pending: () => http.get('/friend/pending'),
  /** 我发出的好友申请（含待处理 / 已拒绝） */
  sent: () => http.get('/friend/sent')
};
