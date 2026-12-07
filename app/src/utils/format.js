function pad(n) {
  return n < 10 ? `0${n}` : `${n}`;
}

/** Date -> yyyy-MM-dd */
export function formatDate(date = new Date()) {
  const d = date instanceof Date ? date : new Date(date);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

/** ISO 字符串 -> MM-dd HH:mm */
export function formatTime(value) {
  if (!value) return '';
  const str = String(value).replace('T', ' ');
  return str.length >= 16 ? `${str.slice(5, 10)} ${str.slice(11, 16)}` : str;
}

/** ISO 字符串 -> HH:mm */
export function formatClock(value) {
  if (!value) return '';
  const str = String(value).replace('T', ' ');
  return str.length >= 16 ? str.slice(11, 16) : '';
}

export function today() {
  return formatDate(new Date());
}

export function addDays(dateStr, days) {
  const d = new Date(`${dateStr}T00:00:00`);
  d.setDate(d.getDate() + days);
  return formatDate(d);
}
