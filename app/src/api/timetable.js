import { http } from '@/utils/request';

export const timetableApi = {
  /** 获取超级课程表（含周日期、节次时间、课程、本周行程与冲突报告） */
  get: (week) => http.get('/timetable', week ? { week } : undefined),
  createCourse: (data) => http.post('/timetable/courses', data),
  updateCourse: (id, data) => http.put(`/timetable/courses/${id}`, data),
  deleteCourse: (id) => http.del(`/timetable/courses/${id}`),
  /** 批量导入课程（可选同步至未来行程及一键 AI 自动编排待办） */
  batchSaveCourses: (data) => http.post('/timetable/courses/batch', data),
  updateSemester: (semesterStartDate) =>
    http.put('/timetable/semester', { semesterStartDate }),
  syncSchedules: (weeksAhead = 4) =>
    http.post(`/timetable/sync-schedules?weeksAhead=${weeksAhead}`),
  /** 跨天 AI 空档自动编排待办 */
  autoArrange: (data) => http.post('/timetable/auto-arrange', data)
};
