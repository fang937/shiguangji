import { http } from '@/utils/request';

export const pushApi = {
  /** 分页获取推送与站内消息 */
  messages: (params) => http.get('/push/messages', params),
  /** 获取未读消息统计 */
  unreadCount: () => http.get('/push/unread-count', null, { showError: false }),
  /** 标记单条已读 */
  markRead: (id) => http.post(`/push/${id}/read`, null, { showError: false }),
  /** 全部标记已读 */
  markAllRead: (type) =>
    http.post(
      type ? `/push/read-all?type=${encodeURIComponent(type)}` : '/push/read-all'
    ),
  /** 删除单条消息 */
  remove: (id) => http.del(`/push/${id}`),
  /** 绑定客户端推送标识（UniPush CID）与设备厂商信息 */
  bindCid: (pushCid, deviceMeta = {}) =>
    http.post('/push/cid', { pushCid, ...deviceMeta }, { showError: false }),
  /** 查看推送通道状态 */
  status: () => http.get('/push/status', null, { showError: false }),
  /** 发送测试推送 */
  test: (data = {}) => http.post('/push/test', data)
};
