import { http } from '@/utils/request';

export const campusApi = {
  /** 解析超星学习通作业/考试/教务周课表文本 */
  parse: (data) => http.post('/campus/parse', data),
  /** 将勾选确认的校园日程批量导入为行程或待办 */
  commit: (items) => http.post('/campus/import', { items })
};
