import { http } from '@/utils/request';

export const shareApi = {
  /** 生成分享链接：{ scheduleIds, level, allowRemark, expireHours } */
  create: (data) => http.post('/share', data),
  /** 解析分享内容（受两级授权约束），返回链接内的全部行程 */
  resolve: (code) => http.get(`/share/${code}`),
  /** 单向复制为本人独立行程（传单条行程的分享码） */
  copy: (shareCode) => http.post('/share/copy', { shareCode }),
  /** 把分享链接推送给好友 */
  send: (shareCode, friendId) => http.post('/share/send', { shareCode, friendId })
};
