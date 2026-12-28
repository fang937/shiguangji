/**
 * 免打扰规则管理（支持每天固定 / 指定某天时间段 / 多天连续 / 多天内每日该时段）
 * - 本地持久化保存完整规则（兼容线上旧版后端仅存 quietStart/quietEnd 的情况）；
 * - 若后端已升级并返回 quietMode/quietStartDate/quietEndDate，自动以服务端为准。
 */
import { getUser } from '@/utils/auth';

const KEY_PREFIX = 'ss_quiet_rule_';

function storageKey(userId) {
  return `${KEY_PREFIX}${userId || 'guest'}`;
}

function shortDate(dateStr) {
  if (!dateStr || dateStr.length < 10) return '';
  return `${Number(dateStr.slice(5, 7))}月${Number(dateStr.slice(8, 10))}日`;
}

function toHHmm(val) {
  if (!val) return '';
  const s = String(val);
  return s.length >= 5 ? s.slice(0, 5) : s;
}

function toDateStr(dateObj) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${dateObj.getFullYear()}-${pad(dateObj.getMonth() + 1)}-${pad(dateObj.getDate())}`;
}

export function defaultQuietRule() {
  return {
    enabled: false,
    mode: 'daily',
    startDate: '',
    endDate: '',
    startTime: '23:00',
    endTime: '07:00'
  };
}

export function saveQuietRule(userId, rule) {
  try {
    uni.setStorageSync(storageKey(userId), {
      enabled: !!rule.enabled,
      mode: rule.mode || 'daily',
      startDate: rule.startDate || '',
      endDate: rule.endDate || '',
      startTime: toHHmm(rule.startTime) || '23:00',
      endTime: toHHmm(rule.endTime) || '07:00'
    });
  } catch (e) {
    // ignore
  }
}

export function clearQuietRule(userId) {
  try {
    uni.removeStorageSync(storageKey(userId));
  } catch (e) {
    // ignore
  }
}

export function loadQuietRule(user) {
  const u = user || getUser() || {};
  const local = (() => {
    try {
      return uni.getStorageSync(storageKey(u.id)) || null;
    } catch (e) {
      return null;
    }
  })();

  const serverHasRange = Boolean(u.quietStart && u.quietEnd);
  const serverHasMode = Boolean(u.quietMode && u.quietMode !== 'daily') || Boolean(u.quietStartDate);

  if (serverHasMode && serverHasRange) {
    const rule = {
      enabled: true,
      mode: u.quietMode || 'daily',
      startDate: u.quietStartDate ? String(u.quietStartDate).slice(0, 10) : '',
      endDate: u.quietEndDate ? String(u.quietEndDate).slice(0, 10) : '',
      startTime: toHHmm(u.quietStart),
      endTime: toHHmm(u.quietEnd)
    };
    saveQuietRule(u.id, rule);
    return rule;
  }

  if (local && local.enabled) {
    if (!serverHasRange) {
      // 服务端明确已清空免打扰时同步关闭
      if (u.id && Object.prototype.hasOwnProperty.call(u, 'quietStart') && !u.quietStart) {
        return { ...local, enabled: false };
      }
    }
    return {
      ...defaultQuietRule(),
      ...local,
      startTime: local.startTime || toHHmm(u.quietStart) || '23:00',
      endTime: local.endTime || toHHmm(u.quietEnd) || '07:00'
    };
  }

  if (serverHasRange) {
    return {
      enabled: true,
      mode: u.quietMode || 'daily',
      startDate: u.quietStartDate ? String(u.quietStartDate).slice(0, 10) : '',
      endDate: u.quietEndDate ? String(u.quietEndDate).slice(0, 10) : '',
      startTime: toHHmm(u.quietStart),
      endTime: toHHmm(u.quietEnd)
    };
  }

  return defaultQuietRule();
}

export function formatQuietModeLabel(mode) {
  const map = {
    daily: '每天固定',
    single_day: '指定某天',
    multi_day_continuous: '多天连续',
    multi_day_daily: '多天定时'
  };
  return map[mode] || '每天固定';
}

export function formatQuietSummary(rule) {
  if (!rule || !rule.enabled) {
    return '点击设置每天、某天或多天免打扰时段';
  }
  const st = toHHmm(rule.startTime) || '23:00';
  const et = toHHmm(rule.endTime) || '07:00';
  const mode = rule.mode || 'daily';

  if (mode === 'single_day' && rule.startDate) {
    const cross = et <= st ? '（至次日）' : '';
    return `${shortDate(rule.startDate)} ${st} — ${et}${cross}`;
  }
  if (mode === 'multi_day_continuous' && rule.startDate) {
    const ed = rule.endDate || rule.startDate;
    return `${shortDate(rule.startDate)} ${st} — ${shortDate(ed)} ${et}`;
  }
  if (mode === 'multi_day_daily' && rule.startDate) {
    const ed = rule.endDate || rule.startDate;
    const cross = et <= st ? '（次日）' : '';
    return `${shortDate(rule.startDate)}~${shortDate(ed)} 每日 ${st}—${et}${cross}`;
  }
  const cross = et <= st ? '（次日）' : '';
  return `每天 ${st} — ${et}${cross}`;
}

function matchesDailyTime(nowHHmm, startHHmm, endHHmm) {
  if (startHHmm === endHHmm) return false;
  if (startHHmm < endHHmm) {
    return nowHHmm >= startHHmm && nowHHmm < endHHmm;
  }
  return nowHHmm >= startHHmm || nowHHmm < endHHmm;
}

export function isInQuietWindow(rule, now = new Date()) {
  if (!rule || !rule.enabled) return false;
  const st = toHHmm(rule.startTime);
  const et = toHHmm(rule.endTime);
  if (!st || !et) return false;

  const pad = (n) => String(n).padStart(2, '0');
  const todayStr = toDateStr(now);
  const nowHHmm = `${pad(now.getHours())}:${pad(now.getMinutes())}`;
  const nowKey = `${todayStr} ${nowHHmm}`;
  const mode = rule.mode || 'daily';

  if (mode === 'single_day') {
    if (!rule.startDate || st === et) return false;
    const sKey = `${rule.startDate} ${st}`;
    let eDate = rule.startDate;
    if (et <= st) {
      const d = new Date(`${rule.startDate}T00:00:00`);
      d.setDate(d.getDate() + 1);
      eDate = toDateStr(d);
    }
    return nowKey >= sKey && nowKey < `${eDate} ${et}`;
  }

  if (mode === 'multi_day_continuous') {
    if (!rule.startDate) return false;
    const ed = rule.endDate || rule.startDate;
    const sKey = `${rule.startDate} ${st}`;
    const eKey = `${ed} ${et}`;
    if (eKey <= sKey) return false;
    return nowKey >= sKey && nowKey < eKey;
  }

  if (mode === 'multi_day_daily') {
    if (!rule.startDate) return false;
    const ed = rule.endDate || rule.startDate;
    if (todayStr < rule.startDate || todayStr > ed) return false;
    return matchesDailyTime(nowHHmm, st, et);
  }

  return matchesDailyTime(nowHHmm, st, et);
}

export function isCurrentUserInQuietWindow(now = new Date()) {
  const user = getUser();
  if (!user) return false;
  return isInQuietWindow(loadQuietRule(user), now);
}
