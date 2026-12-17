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

/** 解析通知可使用的事件类型（与后端识别结果保持一致） */
export const EVENT_TYPES = [
  '会议',
  '课程安排',
  '快递',
  '预约',
  '缴费',
  '面试',
  '订票',
  '其他'
];

export const RRULE_PRESETS = [
  { label: '不重复', value: '' },
  { label: '每天', value: 'FREQ=DAILY;INTERVAL=1' },
  { label: '每周三', value: 'FREQ=WEEKLY;INTERVAL=1;BYDAY=WE' },
  { label: '每月 1 号', value: 'FREQ=MONTHLY;INTERVAL=1' }
];

/** 按星期重复时的可选项（可多选） */
export const RRULE_WEEKDAYS = [
  { label: '周一', value: 'MO' },
  { label: '周二', value: 'TU' },
  { label: '周三', value: 'WE' },
  { label: '周四', value: 'TH' },
  { label: '周五', value: 'FR' },
  { label: '周六', value: 'SA' },
  { label: '周日', value: 'SU' }
];

/** 把 RRule 规则翻译成中文描述，用于列表展示 */
export function describeRrule(rrule) {
  const rule = String(rrule || '').toUpperCase();
  if (!rule) return '';
  const freq = (rule.match(/FREQ=([A-Z]+)/) || [])[1];
  const byDay = (rule.match(/BYDAY=([A-Z,]+)/) || [])[1];
  const byMonthDay = (rule.match(/BYMONTHDAY=([0-9,]+)/) || [])[1];
  if (freq === 'DAILY') return '每天';
  if (freq === 'WEEKLY') {
    if (!byDay) return '每周';
    const names = byDay
      .split(',')
      .map((code) => {
        const hit = RRULE_WEEKDAYS.find((w) => w.value === code);
        return hit ? hit.label : code;
      });
    return `每周 ${names.join('、')}`;
  }
  if (freq === 'MONTHLY') {
    if (!byMonthDay) return '每月';
    return `每月 ${byMonthDay.split(',').join('、')} 号`;
  }
  if (freq === 'YEARLY') return '每年';
  return rrule;
}
