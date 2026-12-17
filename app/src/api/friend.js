import { http } from '@/utils/request';

export const friendApi = {
  request: (friendId) => http.post(`/friend/request?friendId=${friendId}`),
  accept: (id) => http.post(`/friend/${id}/accept`),
  reject: (id) => http.post(`/friend/${id}/reject`),
  remove: (id) => http.del(`/friend/${id}`),
  list: () => http.get('/friend/list'),
  pending: () => http.get('/friend/pending'),
  /** 我发出的好友申请（含待处理 / 已拒绝） */
  sent: () => http.get('/friend/sent')
};
