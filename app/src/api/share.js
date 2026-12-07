import { http } from '@/utils/request';

export const shareApi = {
  /** 生成分享链接：{ scheduleId, level, allowRemark, expireHours } */
  create: (data) => http.post('/share', data),
  /** 解析分享内容（受两级授权约束） */
  resolve: (code) => http.get(`/share/${code}`),
  /** 单向复制为本人独立行程 */
  copy: (shareCode) => http.post('/share/copy', { shareCode })
};
