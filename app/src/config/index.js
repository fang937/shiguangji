/**
 * 客户端运行配置
 * - H5 开发态走 vite 代理（/api 与 /ws/notify）
 * - App 打包态统一从同一服务器源派生 HTTP 与 WebSocket 地址，避免两端地址不一致；
 *   也支持在 App 内通过设置保存自定义后端地址（ss_server_origin）以便演示换网
 */
const DEFAULT_APP_ORIGIN = 'http://192.168.1.149:8080';
const SERVER_ORIGIN_KEY = 'ss_server_origin';

function stripTrailingSlash(url) {
  return String(url || '').replace(/\/+$/, '');
}

/** 读取当前非 H5 端后端源地址（不含 /api） */
export function getServerOrigin() {
  try {
    const saved = uni.getStorageSync(SERVER_ORIGIN_KEY);
    if (saved && /^https?:\/\//i.test(saved)) {
      return stripTrailingSlash(saved);
    }
  } catch (e) {
    // ignore
  }
  return DEFAULT_APP_ORIGIN;
}

export function setServerOrigin(origin) {
  const cleaned = stripTrailingSlash(origin);
  if (!cleaned) {
    uni.removeStorageSync(SERVER_ORIGIN_KEY);
  } else {
    uni.setStorageSync(SERVER_ORIGIN_KEY, cleaned);
  }
}

/** 动态获取 API 基址（确保切换服务器地址后立即生效） */
export function getBaseUrl() {
  // #ifdef H5
  return '/api';
  // #endif
  // #ifndef H5
  return `${getServerOrigin()}/api`;
  // #endif
}

/** 动态获取 WebSocket 地址 */
export function getWsUrl() {
  // #ifdef H5
  return `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws/notify`;
  // #endif
  // #ifndef H5
  const origin = getServerOrigin();
  const wsOrigin = origin.replace(/^https:/i, 'wss:').replace(/^http:/i, 'ws:');
  return `${wsOrigin}/ws/notify`;
  // #endif
}

export const BASE_URL = getBaseUrl();
export const WS_URL = getWsUrl();

export const TOKEN_KEY = 'satoken';
export const USER_KEY = 'ss_user';
export const SHARE_SCHEME = 'smartschedule://share/';
