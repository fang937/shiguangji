import { TOKEN_KEY, USER_KEY } from '@/config';

export function getToken() {
  return uni.getStorageSync(TOKEN_KEY) || '';
}

export function setToken(token) {
  uni.setStorageSync(TOKEN_KEY, token);
}

export function getUser() {
  return uni.getStorageSync(USER_KEY) || null;
}

export function setUser(user) {
  uni.setStorageSync(USER_KEY, user);
}

export function clearAuth() {
  uni.removeStorageSync(TOKEN_KEY);
  uni.removeStorageSync(USER_KEY);
  uni.removeStorageSync('local_remark');
}

export function isLogin() {
  return !!getToken();
}

/** 未登录跳转登录页 */
export function requireLogin() {
  if (isLogin()) return true;
  uni.reLaunch({ url: '/pages/login/index' });
  return false;
}
