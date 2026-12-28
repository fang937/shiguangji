/**
 * 多条日程/待办语音与长文本拆分解析引擎
 * - 优先调用服务端 POST /api/ai/parse-batch（支持 DeepSeek 与服务端多条拆分）；
 * - 若服务端尚未升级该接口（如 404/405）或网络波动，自动在本地分句 + 日期继承 + 调用现有 POST /api/ai/parse 逐条解析，
 *   再结合本地规则补齐时间段起止（startTime / endTime），确保与线上旧版后端 100% 兼容。
 */
import { aiApi } from '@/api/ai';
import { addDays, formatDate, today } from '@/utils/format';

const CN_DIGITS = '零一二三四五六七八九';

const PLACE_KEYWORDS = [
  '大学生活动中心', '学生活动中心', '活动中心', '会议中心', '菜鸟驿站', '快递柜', '快递站',
  '图书馆', '教学楼', '行政楼', '实验楼', '实训楼', '综合楼', '主楼', '自习室',
  '报告厅', '会议室', '体育馆', '体育场', '篮球场', '操场', '食堂', '宿舍',
  '驿站', '咖啡厅', '医院', '机场', '火车站', '地铁站', '公交站', '教室',
  '礼堂', '超市', '银行', '营业厅', '校门口', '公司', '机房', '实验室',
  '北门', '南门', '东门', '西门', '腾讯会议', '训练馆', '游泳馆'
];

const DATE_TIME_START_CUE =
  /^\s*(?:今天|明天|后天|大后天|今晚|明晚|今早|明早|本周|下周|这周|周[一二三四五六日天]|星期[一二三四五六日天]|\d{4}[-/年]\d{1,2}[-/月]\d{1,2}日?|\d{1,2}月\d{1,2}日|凌晨|早上|上午|中午|下午|傍晚|晚上|夜间|\d{1,2}\s*[:：点时]|[零一二三四五六七八九十两]{1,3}\s*[点时])/;

const EXPLICIT_DATE_CUE =
  /(今天|明天|后天|大后天|今晚|明晚|今早|明早|本周|下周|这周|周[一二三四五六日天]|星期[一二三四五六日天]|\d{4}[-/年]\d{1,2}[-/月]\d{1,2}日?|\d{1,2}月\d{1,2}日)/;

const CLAUSE_CONNECTOR_SPLIT =
  /(?:[\r\n。；;!！]+|(?:^|[，,、\s]+)(?:第[一二三四五六七八九十]+(?:条|个|项)?[：:、\s]*|\d+[.、)）]\s*)|[，,]?\s*(?:然后|接着|还有|另外|以及|顺便|再然后|紧接着)\s*)/;

const TIME_RANGE_REGEX =
  /(凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|明晚|夜间)?\s*(\d{1,2}|[零一二三四五六七八九十两]{1,3})\s*[:：点时]\s*(\d{1,2}|半|[零一二三四五六七八九十]{1,3})?\s*分?\s*(?:到|至|-|—|~|～)\s*(凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|明晚|夜间)?\s*(\d{1,2}|[零一二三四五六七八九十两]{1,3})\s*[:：点时]\s*(\d{1,2}|半|[零一二三四五六七八九十]{1,3})?\s*分?/;

function pad(n) {
  return String(n).padStart(2, '0');
}

function cnToInt(value) {
  if (!value) return -1;
  const s = String(value).replace(/两/g, '二').trim();
  const tenIdx = s.indexOf('十');
  if (tenIdx >= 0) {
    const left = s.slice(0, tenIdx);
    const right = s.slice(tenIdx + 1);
    const tens = left ? singleDigit(left) : 1;
    const ones = right ? singleDigit(right) : 0;
    return tens < 0 || ones < 0 ? -1 : tens * 10 + ones;
  }
  return singleDigit(s);
}

function singleDigit(s) {
  if (!s) return -1;
  const c = s[0];
  if (c >= '0' && c <= '9') return Number(c);
  return CN_DIGITS.indexOf(c);
}

function parseFlexibleHour(tok) {
  if (!tok) return null;
  if (/^\d+$/.test(tok)) return Number(tok);
  const v = cnToInt(tok);
  return v >= 0 ? v : null;
}

function parseFlexibleMinute(tok) {
  if (!tok) return 0;
  if (tok === '半') return 30;
  if (/^\d+$/.test(tok)) return Number(tok);
  const v = cnToInt(tok);
  return v >= 0 ? v : 0;
}

function findPeriod(text) {
  const list = ['下午', '晚上', '傍晚', '今晚', '明晚', '夜间', '中午', '正午', '上午', '早上'];
  for (let i = 0; i < list.length; i += 1) {
    if (text.includes(list[i])) return list[i];
  }
  return '';
}

function applyPeriod(hour, period) {
  let h = hour;
  if (
    period &&
    /(下午|晚上|傍晚|今晚|明晚|夜间|中午|正午)/.test(period) &&
    h < 12
  ) {
    h += 12;
  }
  return Math.min(Math.max(h, 0), 23);
}

function detectDateOnly(text) {
  const t = today();
  if (text.includes('大后天')) return addDays(t, 3);
  if (text.includes('后天')) return addDays(t, 2);
  if (text.includes('明天') || text.includes('明早') || text.includes('明晚')) {
    return addDays(t, 1);
  }
  if (text.includes('今天') || text.includes('今晚') || text.includes('今早')) {
    return t;
  }
  const full = text.match(/(\d{4})[-/年](\d{1,2})[-/月](\d{1,2})日?/);
  if (full) {
    return `${full[1]}-${pad(Number(full[2]))}-${pad(Number(full[3]))}`;
  }
  const md = text.match(/(\d{1,2})月(\d{1,2})日/);
  if (md) {
    const y = new Date().getFullYear();
    return `${y}-${pad(Number(md[1]))}-${pad(Number(md[2]))}`;
  }
  const wk = text.match(/(?:周|星期)([一二三四五六日天])/);
  if (wk) {
    const map = { 一: 1, 二: 2, 三: 3, 四: 4, 五: 5, 六: 6, 日: 7, 天: 7 };
    const now = new Date(`${t}T00:00:00`);
    const curDay = now.getDay() === 0 ? 7 : now.getDay();
    const diff = (map[wk[1]] - curDay + 7) % 7;
    return addDays(t, diff);
  }
  return '';
}

/** 拆分为多条日程语句 */
export function splitScheduleClauses(rawText) {
  if (!rawText || !String(rawText).trim()) return [];
  const normalized = String(rawText).replace(/\r/g, '\n').trim();
  const firstPass = normalized.split(CLAUSE_CONNECTOR_SPLIT);
  const clauses = [];
  for (let i = 0; i < firstPass.length; i += 1) {
    const seg = (firstPass[i] || '').trim();
    if (!seg) continue;
    const parts = seg.split(/[，,]/);
    let current = '';
    for (let j = 0; j < parts.length; j += 1) {
      const part = (parts[j] || '').trim();
      if (!part) continue;
      if (current && DATE_TIME_START_CUE.test(part)) {
        if (current.length >= 2) {
          clauses.push(current);
          current = '';
        }
      }
      current = current ? `${current}，${part}` : part;
    }
    if (current) clauses.push(current.trim());
  }
  return clauses.length ? clauses : [normalized];
}

/** 提取某条语句中的时间段（例如 9点到11点、14:00-16:30） */
export function extractTimeRange(clause, fallbackDate) {
  const m = String(clause || '').match(TIME_RANGE_REGEX);
  if (!m) return null;
  const startPeriod = m[1] || findPeriod(clause);
  let sh = parseFlexibleHour(m[2]);
  const sm = parseFlexibleMinute(m[3]);
  const endPeriod = m[4] || '';
  let eh = parseFlexibleHour(m[5]);
  const em = parseFlexibleMinute(m[6]);
  if (sh === null || eh === null) return null;

  sh = applyPeriod(sh, startPeriod);
  if (endPeriod) {
    eh = applyPeriod(eh, endPeriod);
  } else if (/(下午|晚上|傍晚|今晚|明晚|夜间)/.test(startPeriod) && eh < 12) {
    eh += 12;
  } else if (eh < sh && eh + 12 <= 23) {
    eh += 12;
  }
  eh = Math.min(Math.max(eh, 0), 23);

  const date = detectDateOnly(clause) || fallbackDate || today();
  const startTime = `${date}T${pad(sh)}:${pad(Math.min(sm, 59))}:00`;
  let endTime = `${date}T${pad(eh)}:${pad(Math.min(em, 59))}:00`;
  if (endTime <= startTime) {
    const dt = new Date(startTime);
    dt.setHours(dt.getHours() + 1);
    endTime = `${formatDate(dt)}T${pad(dt.getHours())}:${pad(dt.getMinutes())}:00`;
  }
  return { startTime, endTime };
}

function detectLocation(text) {
  let bestIdx = Infinity;
  let bestPlace = '';
  for (let i = 0; i < PLACE_KEYWORDS.length; i += 1) {
    const kw = PLACE_KEYWORDS[i];
    const idx = text.indexOf(kw);
    if (idx >= 0 && idx < bestIdx) {
      bestIdx = idx;
      bestPlace = kw;
    }
  }
  if (bestPlace) {
    const tail = text.slice(bestIdx + bestPlace.length);
    const detail = tail.match(/^([0-9A-Za-z一二三四五六七八九十]{1,6}(?:楼|层|室|号|栋|座)?)/);
    return detail ? bestPlace + detail[1] : bestPlace;
  }
  const m = text.match(/(?:在|地点[:：])\s*([\u4e00-\u9fa5A-Za-z0-9\-]{2,18})/);
  if (!m) return '';
  return m[1].replace(/(开会|上课|取件|取货|讨论|面试|集合|报到|签到|办理|参加|进行|考试|打球)$/, '').trim();
}

function detectTag(text) {
  if (/(会议|开会|汇报|面试|评审|加班|客户|述职|周会|答辩)/.test(text)) return '工作';
  if (/(作业|考试|课程|课表|上课|学习|复习|讲座|论文|图书馆|自习|大创|实验|选课)/.test(text)) return '学习';
  if (/(航班|机场|火车|高铁|酒店|出差|取票|车站|地铁|打车)/.test(text)) return '出行';
  return '生活';
}

function detectEventType(text) {
  if (/(课程|上课|讲座|课表|考试)/.test(text)) return '课程安排';
  if (/(会议|开会|周会)/.test(text)) return '会议';
  if (/(快递|取件)/.test(text)) return '快递';
  if (/(预约|挂号|看诊)/.test(text)) return '预约';
  if (/(缴费|交费|付款)/.test(text)) return '缴费';
  if (/面试/.test(text)) return '面试';
  if (/(订票|车票|机票)/.test(text)) return '订票';
  return '其他';
}

function buildTitle(text, location) {
  let s = String(text || '').trim().replace(/\s+/g, ' ');
  s = s.replace(/^(【[^】]*】|\[[^\]]*\])\s*/, '');
  s = s.replace(/^[\u4e00-\u9fa5A-Za-z]{1,8}[：:]\s*/, '');
  for (let i = 0; i < 4; i += 1) {
    const before = s;
    s = s.replace(/^(今天|明天|后天|大后天|今晚|明晚|今早|明早|本周|下周|这周|周[一二三四五六日天]|星期[一二三四五六日天])\s*/, '');
    s = s.replace(/^(凌晨|早上|上午|中午|下午|傍晚|晚上)?\s*(\d{1,2}|[零一二三四五六七八九十两]{1,3})\s*[:：点时]\s*(\d{1,2}|半|[零一二三四五六七八九十]{1,3})?\s*分?(?:\s*(?:到|至|-|—|~|～)\s*(?:凌晨|早上|上午|中午|下午|傍晚|晚上)?\s*(?:\d{1,2}|[零一二三四五六七八九十两]{1,3})\s*[:：点时]\s*(?:\d{1,2}|半|[零一二三四五六七八九十]{1,3})?\s*分?)?\s*/, '');
    if (location) {
      const esc = location.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
      s = s.replace(new RegExp(`^(?:在|于|地点[:：]?)?\\s*${esc}\\s*(?:召开|举行|举办|有)?\\s*`), '');
    }
    s = s.replace(/^(在|于)\s*/, '');
    if (before === s) break;
  }
  const cut = s.search(/[，,。;；]/);
  const title = (cut > 0 ? s.slice(0, cut) : s).slice(0, 30).trim();
  return title || '新日程';
}

export function localRuleParseClause(clause, inheritedDate) {
  const date = detectDateOnly(clause) || inheritedDate || '';
  const location = detectLocation(clause);
  const range = extractTimeRange(clause, date);
  let startTime = range ? range.startTime : '';
  const endTime = range ? range.endTime : '';

  if (!startTime) {
    const tm = clause.match(/(\d{1,2})\s*[:：点时]\s*(\d{1,2}|半)?/);
    const cnm = clause.match(/([零一二三四五六七八九十两]{1,3})\s*[点时]\s*(半|[零一二三四五六七八九十]{1,3})?/);
    let h = null;
    let m = 0;
    if (tm && (!cnm || tm.index <= cnm.index)) {
      h = Number(tm[1]);
      m = tm[2] === '半' ? 30 : Number(tm[2] || 0);
    } else if (cnm) {
      h = cnToInt(cnm[1]);
      m = cnm[2] === '半' ? 30 : cnm[2] ? cnToInt(cnm[2]) : 0;
    }
    if (h !== null && h >= 0) {
      h = applyPeriod(h, findPeriod(clause));
      startTime = `${date || today()}T${pad(h)}:${pad(Math.min(Math.max(m, 0), 59))}:00`;
    } else if (date) {
      startTime = `${date}T09:00:00`;
    }
  }

  const confident = Boolean(startTime && location);
  return {
    title: buildTitle(clause, location),
    description: clause,
    location,
    startTime,
    endTime,
    deadline: '',
    tag: detectTag(clause),
    eventType: detectEventType(clause),
    confidence: confident ? 1 : 2,
    score: confident ? 0.85 : 0.45
  };
}

function normalizeParsedItem(raw, clauseFallback) {
  const start = raw && raw.startTime ? String(raw.startTime) : '';
  const end = raw && raw.endTime ? String(raw.endTime) : '';
  const deadline = raw && raw.deadline ? String(raw.deadline) : '';
  const effectiveDeadline = deadline || end;
  return {
    selected: true,
    expanded: false,
    title: (raw && raw.title) || (clauseFallback ? clauseFallback.slice(0, 24) : '新日程'),
    description: (raw && raw.description) || clauseFallback || '',
    location: (raw && raw.location) || '',
    tag: (raw && raw.tag) || '生活',
    eventType: (raw && raw.eventType) || '其他',
    confidence: raw && raw.confidence === 1 ? 1 : 2,
    score: raw && raw.score !== undefined && raw.score !== null ? String(raw.score) : '',
    startDate: start ? start.slice(0, 10) : '',
    startClock: start ? start.slice(11, 16) : '',
    endDate: end ? end.slice(0, 10) : start ? start.slice(0, 10) : '',
    endClock: end ? end.slice(11, 16) : '',
    deadlineDate: effectiveDeadline ? effectiveDeadline.slice(0, 10) : '',
    deadlineClock: effectiveDeadline ? effectiveDeadline.slice(11, 16) : ''
  };
}

/**
 * 解析一段可能包含多条日程的文本，返回可直接编辑与批量导入的条目数组
 */
export async function parseMultipleSchedules(rawText) {
  const text = String(rawText || '').trim();
  if (!text) return [];

  // 1) 优先调用后端批量解析接口
  try {
    const batch = await aiApi.parseBatch(text);
    if (Array.isArray(batch) && batch.length > 0) {
      const items = batch.map((item) => normalizeParsedItem(item, text));
      if (items.length === 1) items[0].expanded = true;
      return items;
    }
  } catch (e) {
    // 线上旧版后端尚无 /ai/parse-batch，平滑走本地分句 + 单条 /ai/parse
  }

  // 2) 本地拆条 + 日期继承 + 并行调用 /ai/parse（失败时退回本地规则）
  const clauses = splitScheduleClauses(text);
  let inheritedDate = '';
  const prepared = clauses.map((clause) => {
    const explicitDate = detectDateOnly(clause);
    const useDate = explicitDate || inheritedDate;
    if (explicitDate) {
      inheritedDate = explicitDate;
    }
    const range = extractTimeRange(clause, useDate);
    if (!explicitDate && useDate && !EXPLICIT_DATE_CUE.test(clause)) {
      return {
        clause,
        enriched: `${useDate} ${clause}`,
        inheritedDate: useDate,
        range
      };
    }
    return { clause, enriched: clause, inheritedDate: useDate, range };
  });

  const resolved = await Promise.all(
    prepared.map(async ({ clause, enriched, inheritedDate: inh, range }) => {
      let parsed = null;
      try {
        parsed = await aiApi.parse(enriched);
      } catch (e) {
        parsed = null;
      }
      const local = localRuleParseClause(clause, inh);
      const merged = {
        ...(parsed || {}),
        title: (parsed && parsed.title) || local.title,
        description: (parsed && parsed.description) || clause,
        location: (parsed && parsed.location) || local.location,
        tag: (parsed && parsed.tag) || local.tag,
        eventType: (parsed && parsed.eventType) || local.eventType,
        startTime: (range && range.startTime) || (parsed && parsed.startTime) || local.startTime,
        endTime: (range && range.endTime) || (parsed && parsed.endTime) || local.endTime,
        deadline: (parsed && parsed.deadline) || local.deadline,
        confidence:
          parsed && parsed.confidence === 1
            ? 1
            : local.confidence === 1
              ? 1
              : 2,
        score: parsed && parsed.score !== undefined ? parsed.score : local.score
      };
      return normalizeParsedItem(merged, clause);
    })
  );

  if (resolved.length === 1) resolved[0].expanded = true;
  return resolved;
}
