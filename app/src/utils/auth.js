import { TOKEN_KEY, USER_KEY } from '@/config';

const LOGIN_PREFS_KEY = 'ss_login_prefs';
const SALT = 'sgj#2026!';

function encodeSecret(raw) {
  if (!raw) return '';
  try {
    const chars = [];
    for (let i = 0; i < raw.length; i += 1) {
      chars.push(
        String.fromCharCode(
          raw.charCodeAt(i) ^ SALT.charCodeAt(i % SALT.length)
        )
      );
    }
    return encodeURIComponent(chars.join(''));
  } catch (e) {
    return '';
  }
}

function decodeSecret(encoded) {
  if (!encoded) return '';
  try {
    const raw = decodeURIComponent(encoded);
    const chars = [];
    for (let i = 0; i < raw.length; i += 1) {
      chars.push(
        String.fromCharCode(
          raw.charCodeAt(i) ^ SALT.charCodeAt(i % SALT.length)
        )
      );
    }
    return chars.join('');
  } catch (e) {
    return '';
  }
}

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
  uni.$emit('auth_clearing');
  uni.removeStorageSync(TOKEN_KEY);
  uni.removeStorageSync(USER_KEY);
  uni.removeStorageSync('local_remark');
}

export function isLogin() {
  return !!getToken();
}

/** 读取记住密码与自动登录偏好 */
export function loadLoginPrefs() {
  try {
    const raw = uni.getStorageSync(LOGIN_PREFS_KEY) || {};
    return {
      phone: raw.phone || '',
      password: raw.rememberPassword ? decodeSecret(raw.secret || '') : '',
      rememberPassword: !!raw.rememberPassword,
      autoLogin: raw.autoLogin !== false
    };
  } catch (e) {
    return { phone: '', password: '', rememberPassword: false, autoLogin: true };
  }
}

/** 保存记住密码与自动登录偏好 */
export function saveLoginPrefs({
  phone = '',
  password = '',
  rememberPassword = false,
  autoLogin = true
}) {
  try {
    uni.setStorageSync(LOGIN_PREFS_KEY, {
      phone: String(phone || '').trim(),
      secret: rememberPassword ? encodeSecret(password || '') : '',
      rememberPassword: !!rememberPassword,
      autoLogin: !!autoLogin
    });
  } catch (e) {
    // ignore
  }
}

export function isAutoLoginEnabled() {
  return loadLoginPrefs().autoLogin !== false;
}

/** 退出登录时保留记住的账号密码（如有），仅关闭下一次自动登录以防登出后秒回首页 */
export function markManualLogout() {
  const prefs = loadLoginPrefs();
  saveLoginPrefs({ ...prefs, autoLogin: false });
}

/** 未登录跳转登录页 */
export function requireLogin() {
  if (isLogin()) return true;
  uni.reLaunch({ url: '/pages/login/index' });
  return false;
}
