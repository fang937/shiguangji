import { http } from '@/utils/request';

export const aiApi = {
  /** 仅解析不落库，低置信需用户确认 */
  parse: (text) => http.post('/ai/parse', { text }),
  /** 解析并直接入库 */
  createTodo: (text) => http.post('/ai/todo', { text })
};
