import { http } from '@/utils/request';

export const authApi = {
  sendCode: (phone) =>
    http.post('/auth/send-code', { phone }, { showError: true }),
  login: (phone, code) => http.post('/auth/login', { phone, code })
};
