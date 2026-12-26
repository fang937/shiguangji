import { getBaseUrl } from '@/config';
import { getToken, clearAuth } from '@/utils/auth';

function buildQuery(params) {
  if (!params) return '';
  const parts = [];
  Object.keys(params).forEach((key) => {
    const value = params[key];
    if (value === undefined || value === null || value === '') return;
    parts.push(`${encodeURIComponent(key)}=${encodeURIComponent(value)}`);
  });
  return parts.length ? `?${parts.join('&')}` : '';
}

let redirecting = false;

/**
 * 统一请求封装：自动携带 satoken、统一解包 Result、401 自动回登录页
 */
export function request(options) {
  const {
    url,
    method = 'GET',
    data,
    params,
    header = {},
    showError = true,
    silentAuth = false,
    loading = false
  } = options;

  if (loading) uni.showLoading({ title: '加载中', mask: true });

  const token = getToken();
  return new Promise((resolve, reject) => {
    uni.request({
      url: getBaseUrl() + url + buildQuery(params),
      method,
      data,
      timeout: 15000,
      sslVerify: false,
      header: {
        'Content-Type': 'application/json',
        ...(token ? { satoken: token } : {}),
        ...header
      },
      success: (res) => {
        const body = res.data || {};
        if (res.statusCode === 200 && body.code === 200) {
          resolve(body.data);
          return;
        }
        const code = body.code || res.statusCode;
        if (code === 401) {
          clearAuth();
          if (!silentAuth && !redirecting) {
            redirecting = true;
            uni.showToast({ title: '登录已过期，请重新登录', icon: 'none' });
            setTimeout(() => {
              redirecting = false;
              uni.reLaunch({ url: '/pages/login/index' });
            }, 800);
          }
        } else if (showError) {
          uni.showToast({ title: body.message || '请求失败', icon: 'none' });
        }
        reject(new Error(body.message || '请求失败'));
      },
      fail: (err) => {
        if (showError)
          uni.showToast({
            title: '网络异常，请检查服务是否启动',
            icon: 'none'
          });
        reject(err);
      },
      complete: () => {
        if (loading) uni.hideLoading();
      }
    });
  });
}

export const http = {
  get: (url, params, opts = {}) =>
    request({ url, method: 'GET', params, ...opts }),
  post: (url, data, opts = {}) =>
    request({ url, method: 'POST', data, ...opts }),
  put: (url, data, opts = {}) => request({ url, method: 'PUT', data, ...opts }),
  del: (url, params, opts = {}) =>
    request({ url, method: 'DELETE', params, ...opts })
};
