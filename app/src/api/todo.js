import { http } from '@/utils/request';

export const todoApi = {
  create: (data) => http.post('/todo', data),
  page: (query) => http.get('/todo', query),
  tags: () => http.get('/todo/tags'),
  get: (id) => http.get(`/todo/${id}`),
  update: (id, data) => http.put(`/todo/${id}`, data),
  remove: (id) => http.del(`/todo/${id}`),
  complete: (id) => http.post(`/todo/${id}/complete`),
  postpone: (id, minutes = 30) =>
    http.post(`/todo/${id}/postpone?minutes=${minutes}`),
  abandon: (id) => http.post(`/todo/${id}/abandon`)
};
