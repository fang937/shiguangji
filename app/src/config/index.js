/**
 * 客户端运行配置
 * H5 开发态走 vite 代理（/api），App 真机需填写局域网/服务器地址
 */
// #ifdef H5
export const BASE_URL = '/api';
// #endif
// #ifndef H5
export const BASE_URL = 'http://192.168.1.100:8080/api';
// #endif

/** WebSocket 地址（不含 /api 前缀） */
// #ifdef H5
export const WS_URL = `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws/notify`;
// #endif
// #ifndef H5
export const WS_URL = 'ws://192.168.1.100:8080/ws/notify';
// #endif

export const TOKEN_KEY = 'satoken';
export const USER_KEY = 'ss_user';
export const SHARE_SCHEME = 'smartschedule://share/';
