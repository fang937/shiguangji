/**
 * 日历行程双向同步与导入服务：
 * 1. Android 原生系统日历（CalendarContract.Instances + Events 兜底）：
 *    - 支持运行时动态申请 READ_CALENDAR / WRITE_CALENDAR 权限；
 *    - 支持读取单次事件与重复日程展开实例（会议、课程表、周期日程）；
 *    - 支持把应用行程写入手机自带日历；
 * 2. 全端通用标准 iCalendar（.ics，RFC 5545）解析与导出：
 *    - 支持导入 Apple 日历、华为/小米/OPPO/vivo 日历导出、钉钉、飞书、Outlook、Google Calendar、教务课程表 .ics；
 *    - 支持将拾光集行程导出为标准 .ics 文件。
 */
const READ_PERMISSION = 'android.permission.READ_CALENDAR';
const WRITE_PERMISSION = 'android.permission.WRITE_CALENDAR';

function androidReady() {
  return typeof plus !== 'undefined' && !!plus.android;
}

export function isSupported() {
  return androidReady();
}

function mainActivity() {
  const act = plus.android.runtimeMainActivity();
  plus.android.importClass(act);
  return act;
}

function resolver() {
  const cr = mainActivity().getContentResolver();
  plus.android.importClass(cr);
  return cr;
}

function importClass(name) {
  return plus.android.importClass(name);
}

function parseContentUri(uriStr) {
  const Uri = importClass('android.net.Uri');
  const uri = Uri.parse(uriStr);
  plus.android.importClass(uri);
  return uri;
}

function queryResolver(contentResolver, uri, sortOrder) {
  return plus.android.invoke(
    contentResolver,
    'query',
    uri,
    null,
    null,
    null,
    sortOrder || null
  );
}

function checkPermission(permission) {
  try {
    const activity = mainActivity();
    return activity.checkSelfPermission(permission) === 0;
  } catch (e) {
    return false;
  }
}

/** 检查日历读写权限 */
export function checkPermissions() {
  if (!androidReady()) {
    return { supported: false, granted: false, read: false, write: false };
  }
  const read = checkPermission(READ_PERMISSION);
  const write = checkPermission(WRITE_PERMISSION);
  return { supported: true, granted: read && write, read, write };
}

/** 主动发起 Android 运行时日历权限弹窗 */
export function requestCalendarPermissions() {
  return new Promise((resolve) => {
    if (!androidReady()) {
      resolve({ supported: false, granted: false, read: false, write: false });
      return;
    }
    const current = checkPermissions();
    if (current.granted) {
      resolve(current);
      return;
    }
    try {
      plus.android.requestPermissions(
        [READ_PERMISSION, WRITE_PERMISSION],
        () => resolve(checkPermissions()),
        () => resolve(checkPermissions())
      );
    } catch (e) {
      resolve(checkPermissions());
    }
  });
}

/** 打开本应用系统设置页，便于用户手动授予日历权限 */
export function openAppSettings() {
  if (!androidReady()) return;
  try {
    const Intent = importClass('android.content.Intent');
    const Uri = importClass('android.net.Uri');
    const Settings = importClass('android.provider.Settings');
    const activity = mainActivity();
    const intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
    intent.setData(Uri.parse(`package:${activity.getPackageName()}`));
    activity.startActivity(intent);
  } catch (e) {
    // 忽略：部分 ROM 不支持该入口
  }
}

function pickWritableCalendarId(contentResolver) {
  const calendarsUri = parseContentUri('content://com.android.calendar/calendars');
  const cursor = queryResolver(contentResolver, calendarsUri, null);
  if (!cursor) throw new Error('无法查询手机日历账户，请检查日历权限');
  plus.android.importClass(cursor);
  let calendarId = null;
  try {
    while (cursor.moveToNext()) {
      const idIdx = cursor.getColumnIndex('_id');
      const accessIdx = cursor.getColumnIndex('calendar_access_level');
      const visibleIdx = cursor.getColumnIndex('visible');
      if (idIdx < 0) continue;
      const id = cursor.getLong(idIdx);
      const access = accessIdx >= 0 ? cursor.getInt(accessIdx) : 0;
      const visible = visibleIdx >= 0 ? cursor.getInt(visibleIdx) : 1;
      if (id > 0 && visible === 1 && access >= 500) {
        calendarId = id;
        break;
      }
    }
  } finally {
    cursor.close();
  }
  return calendarId;
}

/**
 * 将应用行程写入系统日历
 * @param {Array} schedules 行程数组（title/startTime/endTime/location/remark）
 * @returns {Promise<{written:number, skipped:number, failed:number}>}
 */
export async function exportToSystemCalendar(schedules) {
  if (!androidReady()) {
    throw new Error('写入手机系统日历仅在 Android App 内可用，H5 可使用下方「导出 .ics」');
  }
  const permission = await requestCalendarPermissions();
  if (!permission.read || !permission.write) {
    throw new Error('导出需要日历读写权限，请在系统设置中开启');
  }
  const contentResolver = resolver();
  const eventsUri = parseContentUri('content://com.android.calendar/events');
  const ContentValues = importClass('android.content.ContentValues');
  const JLong = importClass('java.lang.Long');
  const JInteger = importClass('java.lang.Integer');
  const calendarId = pickWritableCalendarId(contentResolver);
  if (calendarId === null) {
    throw new Error('没有可写的可见日历，请先在手机日历中启用可编辑的日历账户');
  }

  let written = 0;
  let skipped = 0;
  let failed = 0;
  for (const schedule of schedules || []) {
    if (!schedule.startTime || !schedule.endTime) {
      skipped += 1;
      continue;
    }
    const start = new Date(
      String(schedule.startTime).replace('T', ' ').replace(/-/g, '/')
    ).getTime();
    const end = new Date(
      String(schedule.endTime).replace('T', ' ').replace(/-/g, '/')
    ).getTime();
    if (!start || !end || end <= start) {
      skipped += 1;
      continue;
    }
    try {
      const values = new ContentValues();
      plus.android.importClass(values);
      values.put('calendar_id', JLong.valueOf(String(Math.floor(calendarId))));
      values.put('title', String(schedule.title || '智能行程'));
      values.put('description', String(schedule.remark || '由拾光集同步'));
      values.put('eventLocation', String(schedule.location || ''));
      values.put('dtstart', JLong.valueOf(String(Math.floor(start))));
      values.put('dtend', JLong.valueOf(String(Math.floor(end))));
      values.put('eventTimezone', 'Asia/Shanghai');
      values.put('hasAlarm', JInteger.valueOf(1));
      const inserted = plus.android.invoke(contentResolver, 'insert', eventsUri, values);
      if (inserted) written += 1;
      else failed += 1;
    } catch (e) {
      failed += 1;
    }
  }
  return { written, skipped, failed };
}

/**
 * 读取 Android 手机系统日历事件（优先使用 CalendarContract.Instances 展开重复日程，异常自动降级到 Events）
 * @param {string} startDate yyyy-MM-dd
 * @param {string} endDate yyyy-MM-dd
 * @returns {Promise<Array>} 事件列表
 */
export async function importFromSystemCalendar(startDate, endDate) {
  if (!androidReady()) {
    throw new Error('读取手机系统日历仅在 Android App 内可用，H5 可使用 .ics 日历导入');
  }
  const permission = await requestCalendarPermissions();
  if (!permission.read) {
    throw new Error('缺少读取日历权限，请允许授权或在系统设置中开启');
  }
  const start = new Date(`${startDate}T00:00:00`).getTime();
  const end = new Date(`${endDate}T23:59:59`).getTime();
  const contentResolver = resolver();

  try {
    return queryCalendarInstances(contentResolver, start, end);
  } catch (e) {
    return queryCalendarEventsFallback(contentResolver, start, end);
  }
}

function queryCalendarInstances(contentResolver, startMillis, endMillis) {
  const uri = parseContentUri(
    `content://com.android.calendar/instances/when/${Math.floor(startMillis)}/${Math.floor(endMillis)}`
  );
  const cursor = queryResolver(contentResolver, uri, 'begin ASC');
  if (!cursor) throw new Error('无法查询重复日程');
  plus.android.importClass(cursor);
  const result = [];
  const seen = new Set();
  try {
    while (cursor.moveToNext()) {
      const eventId = safeLong(cursor, 'event_id') || safeLong(cursor, '_id');
      const begin = safeLong(cursor, 'begin');
      const end = safeLong(cursor, 'end');
      const allDay = safeInt(cursor, 'allDay') === 1;
      if (!begin || begin < startMillis || begin > endMillis) continue;

      const title = (safeString(cursor, 'title') || '未命名日程').trim();
      const location = (safeString(cursor, 'eventLocation') || '').trim();
      const description = (safeString(cursor, 'description') || '').trim();
      const calendarName = (safeString(cursor, 'calendar_displayName') || '系统日历').trim();

      const { startTime, endTime } = normalizeRange(begin, end, allDay);
      const key = `${eventId}_${startTime}_${title}`;
      if (seen.has(key)) continue;
      seen.add(key);

      result.push({
        uid: key,
        systemId: eventId,
        title,
        location,
        description,
        calendarName,
        allDay,
        startTime,
        endTime
      });
    }
  } finally {
    cursor.close();
  }
  return result;
}

function queryCalendarEventsFallback(contentResolver, startMillis, endMillis) {
  const eventsUri = parseContentUri('content://com.android.calendar/events');
  const cursor = queryResolver(contentResolver, eventsUri, 'dtstart ASC');
  if (!cursor) throw new Error('系统日历查询失败，请检查日历权限和账户');
  plus.android.importClass(cursor);
  const result = [];
  try {
    while (cursor.moveToNext()) {
      if (safeInt(cursor, 'deleted') === 1) continue;
      const eventStart = safeLong(cursor, 'dtstart');
      const eventEnd = safeLong(cursor, 'dtend');
      const allDay = safeInt(cursor, 'allDay') === 1;
      if (!eventStart || eventStart < startMillis || eventStart > endMillis) continue;

      const eventId = safeLong(cursor, '_id');
      const title = (safeString(cursor, 'title') || '未命名日程').trim();
      const location = (safeString(cursor, 'eventLocation') || '').trim();
      const description = (safeString(cursor, 'description') || '').trim();
      const calendarName = (safeString(cursor, 'calendar_displayName') || '系统日历').trim();
      const { startTime, endTime } = normalizeRange(eventStart, eventEnd, allDay);

      result.push({
        uid: `${eventId}_${startTime}_${title}`,
        systemId: eventId,
        title,
        location,
        description,
        calendarName,
        allDay,
        startTime,
        endTime
      });
    }
  } finally {
    cursor.close();
  }
  return result;
}

function normalizeRange(startMillis, endMillis, allDay) {
  if (allDay) {
    // Android 全天事件以 UTC 0 点存储，转换为本地日期 09:00 ~ 18:00
    const utcDate = new Date(startMillis);
    const pad = (n) => String(n).padStart(2, '0');
    const y = utcDate.getUTCFullYear();
    const m = pad(utcDate.getUTCMonth() + 1);
    const d = pad(utcDate.getUTCDate());
    return {
      startTime: `${y}-${m}-${d}T09:00:00`,
      endTime: `${y}-${m}-${d}T18:00:00`
    };
  }
  const safeEnd = endMillis && endMillis > startMillis ? endMillis : startMillis + 3600000;
  return {
    startTime: formatLocalDateTime(startMillis),
    endTime: formatLocalDateTime(safeEnd)
  };
}

function safeLong(cursor, col) {
  const idx = cursor.getColumnIndex(col);
  return idx >= 0 ? cursor.getLong(idx) : 0;
}

function safeInt(cursor, col) {
  const idx = cursor.getColumnIndex(col);
  return idx >= 0 ? cursor.getInt(idx) : 0;
}

function safeString(cursor, col) {
  const idx = cursor.getColumnIndex(col);
  return idx >= 0 ? cursor.getString(idx) || '' : '';
}

function formatLocalDateTime(millis) {
  const d = new Date(millis);
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(
    d.getHours()
  )}:${pad(d.getMinutes())}:00`;
}

/**
 * 解析 RFC 5545 标准 .ics（iCalendar）文本为待导入行程列表
 * 兼容 Apple/华为/小米/OPPO/vivo/钉钉/飞书/Outlook/Google/教务课程表 .ics
 */
export function parseIcsText(rawText) {
  if (!rawText || !String(rawText).trim()) return [];
  const rawLines = String(rawText).replace(/\r\n/g, '\n').replace(/\r/g, '\n').split('\n');
  const lines = [];
  for (let i = 0; i < rawLines.length; i += 1) {
    const line = rawLines[i];
    if ((line.startsWith(' ') || line.startsWith('\t')) && lines.length > 0) {
      lines[lines.length - 1] += line.slice(1);
    } else {
      lines.push(line);
    }
  }

  const events = [];
  let inEvent = false;
  let props = {};
  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i];
    const upper = line.trim().toUpperCase();
    if (upper === 'BEGIN:VEVENT') {
      inEvent = true;
      props = {};
      continue;
    }
    if (upper === 'END:VEVENT') {
      if (inEvent) {
        const parsed = buildEventFromIcsProps(props, events.length);
        if (parsed) events.push(parsed);
      }
      inEvent = false;
      props = {};
      continue;
    }
    if (!inEvent || !line.trim()) continue;
    const colon = line.indexOf(':');
    if (colon <= 0) continue;
    const left = line.slice(0, colon).trim();
    const val = line.slice(colon + 1).trim();
    const semi = left.indexOf(';');
    const key = (semi >= 0 ? left.slice(0, semi) : left).toUpperCase();
    const params = semi >= 0 ? left.slice(semi + 1) : '';
    if (!(key in props)) {
      props[key] = val;
      if (params) props[`${key}_PARAMS`] = params;
    }
  }
  return events;
}

function buildEventFromIcsProps(props, idx) {
  const dtStart = props.DTSTART;
  if (!dtStart) return null;
  const startParams = props.DTSTART_PARAMS || '';
  const allDay =
    /VALUE=DATE/i.test(startParams) || /^\d{8}$/.test(dtStart.trim());
  const start = parseIcsDate(dtStart, false);
  if (!start) return null;

  let end = null;
  if (props.DTEND) {
    end = parseIcsDate(props.DTEND, allDay);
  } else if (props.DURATION) {
    const durMs = parseIcsDurationMs(props.DURATION);
    if (durMs > 0) end = new Date(start.getTime() + durMs);
  }

  let startTime;
  let endTime;
  if (allDay) {
    const y = start.getFullYear();
    const m = String(start.getMonth() + 1).padStart(2, '0');
    const d = String(start.getDate()).padStart(2, '0');
    startTime = `${y}-${m}-${d}T09:00:00`;
    endTime = `${y}-${m}-${d}T18:00:00`;
  } else {
    const endDate =
      end && end.getTime() > start.getTime()
        ? end
        : new Date(start.getTime() + 3600000);
    startTime = formatLocalDateTime(start.getTime());
    endTime = formatLocalDateTime(endDate.getTime());
  }

  const title = unescapeIcs(props.SUMMARY || '').trim() || '日历导入行程';
  const location = unescapeIcs(props.LOCATION || '').trim();
  const description = unescapeIcs(props.DESCRIPTION || '').trim();
  return {
    uid: `ics_${idx}_${startTime}_${title}`,
    title: title.slice(0, 60),
    location: location.slice(0, 120),
    description: description.slice(0, 400),
    calendarName: 'ICS 日历文件',
    allDay,
    startTime,
    endTime
  };
}

function parseIcsDate(raw, isEndAllDay) {
  const s = String(raw || '').trim();
  if (/^\d{8}$/.test(s)) {
    const y = Number(s.slice(0, 4));
    const m = Number(s.slice(4, 6)) - 1;
    const d = Number(s.slice(6, 8));
    const dt = new Date(y, m, d, 0, 0, 0);
    if (isEndAllDay) dt.setDate(dt.getDate() - 1);
    return dt;
  }
  const m = s.match(/^(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})(Z)?$/i);
  if (m) {
    if (m[7]) {
      return new Date(
        Date.UTC(
          Number(m[1]),
          Number(m[2]) - 1,
          Number(m[3]),
          Number(m[4]),
          Number(m[5]),
          Number(m[6])
        )
      );
    }
    return new Date(
      Number(m[1]),
      Number(m[2]) - 1,
      Number(m[3]),
      Number(m[4]),
      Number(m[5]),
      Number(m[6])
    );
  }
  const fallback = new Date(s);
  return Number.isNaN(fallback.getTime()) ? null : fallback;
}

function parseIcsDurationMs(raw) {
  const m = String(raw || '')
    .trim()
    .match(/^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$/i);
  if (!m) return 0;
  const days = Number(m[1] || 0);
  const hours = Number(m[2] || 0);
  const mins = Number(m[3] || 0);
  const secs = Number(m[4] || 0);
  return (((days * 24 + hours) * 60 + mins) * 60 + secs) * 1000;
}

function unescapeIcs(str) {
  return String(str || '')
    .replace(/\\n/gi, '\n')
    .replace(/\\,/g, ',')
    .replace(/\\;/g, ';')
    .replace(/\\\\/g, '\\');
}

/** 浏览器/H5 选择本地 .ics 日历文件并读取内容 */
export function pickIcsFile() {
  return new Promise((resolve, reject) => {
    // #ifdef H5
    try {
      const input = document.createElement('input');
      input.type = 'file';
      input.accept = '.ics,.ical,text/calendar,text/plain';
      input.onchange = (e) => {
        const file = e.target && e.target.files && e.target.files[0];
        if (!file) {
          resolve('');
          return;
        }
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result || ''));
        reader.onerror = () => reject(new Error('读取日历文件失败'));
        reader.readAsText(file, 'utf-8');
      };
      input.click();
    } catch (e) {
      reject(new Error('当前环境不支持文件选择器，请粘贴 .ics 内容'));
    }
    // #endif
    // #ifndef H5
    reject(new Error('App 端请优先使用「手机系统日历」一键读取，或在下方粘贴 .ics 文本'));
    // #endif
  });
}

/** 将行程列表生成标准 .ics 字符串并在 H5 触发下载（App 端复制到剪贴板） */
export function exportSchedulesToIcs(schedules) {
  const pad = (n) => String(n).padStart(2, '0');
  const toIcsStamp = (iso) => {
    const d = new Date(String(iso).replace('T', ' ').replace(/-/g, '/'));
    if (Number.isNaN(d.getTime())) return '';
    return `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}T${pad(
      d.getHours()
    )}${pad(d.getMinutes())}${pad(d.getSeconds())}`;
  };
  const esc = (s) =>
    String(s || '')
      .replace(/\\/g, '\\\\')
      .replace(/,/g, '\\,')
      .replace(/;/g, '\\;')
      .replace(/\r?\n/g, '\\n');

  const lines = [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//Shiguangji//Smart Scheduling//CN',
    'CALSCALE:GREGORIAN',
    'X-WR-CALNAME:拾光集行程',
    'X-WR-TIMEZONE:Asia/Shanghai'
  ];
  let count = 0;
  (schedules || []).forEach((s, idx) => {
    const dtStart = toIcsStamp(s.startTime);
    const dtEnd = toIcsStamp(s.endTime);
    if (!dtStart || !dtEnd) return;
    count += 1;
    lines.push('BEGIN:VEVENT');
    lines.push(`UID:shiguangji-${s.id || idx}-${dtStart}@smartschedule`);
    lines.push(`DTSTART;TZID=Asia/Shanghai:${dtStart}`);
    lines.push(`DTEND;TZID=Asia/Shanghai:${dtEnd}`);
    lines.push(`SUMMARY:${esc(s.title || '拾光集行程')}`);
    if (s.location) lines.push(`LOCATION:${esc(s.location)}`);
    if (s.remark) lines.push(`DESCRIPTION:${esc(s.remark)}`);
    lines.push('END:VEVENT');
  });
  lines.push('END:VCALENDAR');
  const content = lines.join('\r\n');

  // #ifdef H5
  if (count > 0 && typeof document !== 'undefined') {
    const blob = new Blob([content], { type: 'text/calendar;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `shiguangji-schedules.ics`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
  // #endif
  // #ifndef H5
  if (count > 0) {
    uni.setClipboardData({ data: content });
  }
  // #endif
  return { count, content };
}

/** 生成 3 条示例 .ics 日历内容，便于一键演示日历行程导入 */
export function buildSampleIcs(baseDate) {
  const clean = String(baseDate || '').replace(/-/g, '') || '20261227';
  return [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//Shiguangji Demo//CN',
    'BEGIN:VEVENT',
    'SUMMARY:项目周会与进度同步',
    'LOCATION:A栋 302 会议室',
    'DESCRIPTION:核对本周迭代里程碑与测试清单',
    `DTSTART;TZID=Asia/Shanghai:${clean}T093000`,
    `DTEND;TZID=Asia/Shanghai:${clean}T103000`,
    'END:VEVENT',
    'BEGIN:VEVENT',
    'SUMMARY:客户需求访谈',
    'LOCATION:软件园 B 座咖啡厅',
    'DESCRIPTION:确认交付细节与演示流程',
    `DTSTART;TZID=Asia/Shanghai:${clean}T140000`,
    `DTEND;TZID=Asia/Shanghai:${clean}T153000`,
    'END:VEVENT',
    'BEGIN:VEVENT',
    'SUMMARY:健身房力量训练',
    'LOCATION:乐刻运动馆',
    'DESCRIPTION:晚间有氧+核心训练',
    `DTSTART;TZID=Asia/Shanghai:${clean}T190000`,
    `DTEND;TZID=Asia/Shanghai:${clean}T200000`,
    'END:VEVENT',
    'END:VCALENDAR'
  ].join('\r\n');
}

export { READ_PERMISSION, WRITE_PERMISSION };
