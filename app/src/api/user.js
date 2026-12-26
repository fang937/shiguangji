import { http } from '@/utils/request';

export const userApi = {
  me: (opts = {}) => http.get('/user/me', null, opts),
  update: (data) => http.put('/user/me', data),
  setPassword: (data) => http.post('/user/password', data),
  logout: () => http.post('/user/logout')
};
