import axios from 'axios';
import { ElMessage } from 'element-plus';
import router from '@/router';

const http = axios.create({
  baseURL: '/api',
  timeout: 15000
});

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('satoken');
  if (token) {
    config.headers.satoken = token;
  }
  return config;
});

http.interceptors.response.use(
  (response) => {
    const body = response.data;
    if (body && body.code === 200) {
      return body.data;
    }
    const code = body ? body.code : 500;
    if (code === 401) {
      localStorage.removeItem('satoken');
      localStorage.removeItem('admin_user');
      ElMessage.error('登录已过期，请重新登录');
      router.replace('/login');
    } else {
      ElMessage.error((body && body.message) || '请求失败');
    }
    return Promise.reject(new Error((body && body.message) || '请求失败'));
  },
  (error) => {
    const status = error.response && error.response.status;
    if (status === 401) {
      localStorage.removeItem('satoken');
      router.replace('/login');
    }
    ElMessage.error('网络异常，请确认后端服务已启动');
    return Promise.reject(error);
  }
);

export default http;
