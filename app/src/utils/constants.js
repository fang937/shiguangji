/** 状态与枚举文案 */

export const TODO_STATUS = {
  PENDING: 0,
  DONE: 1,
  POSTPONED: 2,
  ABANDONED: 3
};

export const TODO_STATUS_TEXT = {
  0: '待办',
  1: '已完成',
  2: '已延期',
  3: '已放弃'
};

export const PRIORITY_TEXT = {
  1: '低',
  2: '中',
  3: '高'
};

export const SCHEDULE_STATUS_TEXT = {
  0: '待开始',
  1: '进行中',
  2: '已完成',
  3: '已取消'
};

export const GRANT_STATUS_TEXT = {
  0: '生效中',
  1: '已撤回',
  2: '已过期'
};

export const TAGS = ['学习', '生活', '工作', '出行'];

export const RRULE_PRESETS = [
  { label: '不重复', value: '' },
  { label: '每天', value: 'FREQ=DAILY;INTERVAL=1' },
  { label: '每周三', value: 'FREQ=WEEKLY;INTERVAL=1;BYDAY=WE' },
  { label: '每月 1 号', value: 'FREQ=MONTHLY;INTERVAL=1' }
];
