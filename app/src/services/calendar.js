/**
 * 系统日历双向同步（Android CalendarProvider）
 * 仅 App 端可用；H5 返回不支持。所有调用均做异常兜底，避免因 ROM 差异导致崩溃。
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
  return plus.android.runtimeMainActivity();
}

function resolver() {
  return mainActivity().getContentResolver();
}

function importClass(name) {
  return plus.android.importClass(name);
}

function checkPermission(permission) {
  try {
    const activity = mainActivity();
    return activity.checkSelfPermission(permission) === 0;
  } catch (e) {
    return false;
  }
}

/** 检查日历读写权限，缺失时提示用户到系统设置开启 */
export function checkPermissions() {
  if (!androidReady()) {
    return { supported: false, granted: false };
  }
  const read = checkPermission(READ_PERMISSION);
  const write = checkPermission(WRITE_PERMISSION);
  return { supported: true, granted: read && write, read, write };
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
  const Calendars = importClass('android.provider.CalendarContract$Calendars');
  const cursor = contentResolver.query(
    Calendars.CONTENT_URI,
    null,
    null,
    null,
    null
  );
  if (!cursor) return null;
  plus.android.importClass(cursor);
  let calendarId = null;
  try {
    while (cursor.moveToNext()) {
      const id = cursor.getLong(cursor.getColumnIndex('_id'));
      const access = cursor.getInt(
        cursor.getColumnIndex('calendar_access_level')
      );
      const visible = cursor.getInt(cursor.getColumnIndex('visible'));
      if (visible === 1 && access >= 500) {
        calendarId = id;
        break;
      }
      if (calendarId === null) calendarId = id;
    }
  } finally {
    cursor.close();
  }
  return calendarId;
}

/**
 * 将应用行程写入系统日历
 * @param {Array} schedules 行程数组（title/startTime/endTime/location/remark）
 * @returns {Promise<{written:number, skipped:number}>}
 */
export async function exportToSystemCalendar(schedules) {
  if (!androidReady()) {
    throw new Error('系统日历同步仅在 Android App 内可用');
  }
  const permission = checkPermissions();
  if (!permission.granted) {
    throw new Error('缺少日历读写权限，请在系统设置中开启');
  }
  const contentResolver = resolver();
  const Events = importClass('android.provider.CalendarContract$Events');
  const ContentValues = importClass('android.content.ContentValues');
  const calendarId = pickWritableCalendarId(contentResolver);
  if (calendarId === null) {
    throw new Error('系统日历中没有可用日历账户');
  }

  let written = 0;
  let skipped = 0;
  for (const schedule of schedules || []) {
    if (!schedule.startTime || !schedule.endTime) {
      skipped += 1;
      continue;
    }
    const start = new Date(
      String(schedule.startTime).replace('T', ' ')
    ).getTime();
    const end = new Date(String(schedule.endTime).replace('T', ' ')).getTime();
    if (!start || !end || end <= start) {
      skipped += 1;
      continue;
    }
    try {
      const values = new ContentValues();
      values.put(Events.CALENDAR_ID, calendarId);
      values.put(Events.TITLE, schedule.title || '智能行程');
      values.put(
        Events.DESCRIPTION,
        schedule.remark || '由 AI 智能行程协同同步'
      );
      values.put(Events.EVENT_LOCATION, schedule.location || '');
      values.put(Events.DTSTART, start);
      values.put(Events.DTEND, end);
      values.put(Events.TIMEZONE, 'Asia/Shanghai');
      values.put(Events.HAS_ALARM, 1);
      contentResolver.insert(Events.CONTENT_URI, values);
      written += 1;
    } catch (e) {
      skipped += 1;
    }
  }
  return { written, skipped };
}

/**
 * 读取系统日历事件
 * @param {string} startDate yyyy-MM-dd
 * @param {string} endDate yyyy-MM-dd
 * @returns {Promise<Array>} 事件列表
 */
export async function importFromSystemCalendar(startDate, endDate) {
  if (!androidReady()) {
    throw new Error('系统日历同步仅在 Android App 内可用');
  }
  const permission = checkPermissions();
  if (!permission.granted) {
    throw new Error('缺少日历读写权限，请在系统设置中开启');
  }
  const start = new Date(`${startDate}T00:00:00`).getTime();
  const end = new Date(`${endDate}T23:59:59`).getTime();
  const contentResolver = resolver();
  const Events = importClass('android.provider.CalendarContract$Events');
  const cursor = contentResolver.query(
    Events.CONTENT_URI,
    null,
    null,
    null,
    'dtstart ASC'
  );
  if (!cursor) return [];
  plus.android.importClass(cursor);
  const result = [];
  try {
    while (cursor.moveToNext()) {
      const eventStart = cursor.getLong(cursor.getColumnIndex('dtstart'));
      const eventEnd = cursor.getLong(cursor.getColumnIndex('dtend'));
      if (!eventStart || eventStart < start || eventStart > end) continue;
      result.push({
        systemId: cursor.getLong(cursor.getColumnIndex('_id')),
        title: cursor.getString(cursor.getColumnIndex('title')) || '未命名事件',
        location:
          cursor.getString(cursor.getColumnIndex('eventLocation')) || '',
        description:
          cursor.getString(cursor.getColumnIndex('description')) || '',
        startTime: formatLocalDateTime(eventStart),
        endTime: formatLocalDateTime(eventEnd || eventStart + 3600000)
      });
    }
  } finally {
    cursor.close();
  }
  return result;
}

function formatLocalDateTime(millis) {
  const d = new Date(millis);
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(
    d.getHours()
  )}:${pad(d.getMinutes())}:00`;
}

export { READ_PERMISSION, WRITE_PERMISSION };
