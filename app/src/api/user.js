import { http } from '@/utils/request';

export const userApi = {
  me: () => http.get('/user/me'),
  update: (data) => http.put('/user/me', data),
  logout: () => http.post('/user/logout')
};
