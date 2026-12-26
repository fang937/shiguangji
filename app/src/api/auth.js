import { http } from '@/utils/request';

export const authApi = {
  sendCode: (phone) =>
    http.post('/auth/send-code', { phone }, { showError: true }),
  login: (phone, code, password) =>
    http.post('/auth/login', {
      phone,
      code,
      ...(password ? { password } : {})
    }),
  loginByPassword: (phone, password, opts = {}) =>
    http.post('/auth/login-password', { phone, password }, opts)
};
