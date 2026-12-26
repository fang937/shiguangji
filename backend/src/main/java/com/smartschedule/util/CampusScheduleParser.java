package com.smartschedule.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.dto.ScheduleCreateRequest;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/**
 * 纯自研校园/学习通日程解析引擎（不调用 Muse 或任何第三方课表服务）：
 * 1. 超星学习通作业 / 实验 / 测验 DDL（支持“截止时间：YYYY-MM-DD HH:mm”、“MM月DD日 HH:mm”、“剩余N天”）；
 * 2. 考试日程（自动识别“考试/测验/答辩”，标记硬约束与提前 30 分钟提醒）；
 * 3. 高校周课表（支持“周一 第1-2节 ... [1-16周]/[单周]/[双周]”文本、WakeUp/教务 JSON、标准 .ics）。
 */
public final class CampusScheduleParser {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private static final Pattern FULL_DATE_TIME =
      Pattern.compile("(20\\d{2})[-/.年](\\d{1,2})[-/.月](\\d{1,2})日?\\s*(\\d{1,2})[:：](\\d{2})(?:\\s*[-~至到]\\s*(\\d{1,2})[:：](\\d{2}))?");
  private static final Pattern MD_DATE_TIME =
      Pattern.compile("(?<!\\d)(\\d{1,2})[月/](\\d{1,2})日?\\s*(\\d{1,2})[:：](\\d{2})(?:\\s*[-~至到]\\s*(\\d{1,2})[:：](\\d{2}))?");
  private static final Pattern RELATIVE_DAYS =
      Pattern.compile("剩余\\s*(\\d{1,2})\\s*天(?:\\s*(\\d{1,2})\\s*小时)?");
  private static final Pattern WEEKDAY_PATTERN =
      Pattern.compile("(?:(?:星期|周)([一二三四五六日天1-7])|\\b(Mon|Tue|Wed|Thu|Fri|Sat|Sun)(?:day)?\\b)", Pattern.CASE_INSENSITIVE);
  private static final Pattern PERIOD_PATTERN =
      Pattern.compile("第?\\s*(\\d{1,2})\\s*[-~至到]\\s*(\\d{1,2})\\s*节?");
  private static final Pattern TIME_RANGE_PATTERN =
      Pattern.compile("(\\d{1,2})[:：](\\d{2})\\s*[-~至到]\\s*(\\d{1,2})[:：](\\d{2})");
  private static final Pattern WEEK_RANGE_PATTERN =
      Pattern.compile("(\\d{1,2})\\s*[-~至到]\\s*(\\d{1,2})\\s*周");
  private static final Pattern LOCATION_PATTERN =
      Pattern.compile("(?:地点|教室|考场|位置)[:：]\\s*([^\\s,，;；\\[\\]【】]+(?:\\s*[A-Za-z0-9\\-一二三四五六七八九十楼室]+)?)");
  private static final Pattern BUILDING_TOKEN =
      Pattern.compile("([\\u4e00-\\u9fa5A-Za-z]{1,8}(?:楼|馆|室|教|中心|操场|机房)[A-Za-z0-9\\-]*\\d{2,4}|教[一二三四五六七八九十\\d]+[-\\s]?\\d{2,4})");
  private static final Pattern COURSE_BOOK_TITLE = Pattern.compile("《([^》]{1,40})》");

  private static final Map<Integer, LocalTime[]> PERIOD_SLOTS = new LinkedHashMap<>();

  static {
    PERIOD_SLOTS.put(1, new LocalTime[] {LocalTime.of(8, 0), LocalTime.of(8, 45)});
    PERIOD_SLOTS.put(2, new LocalTime[] {LocalTime.of(8, 55), LocalTime.of(9, 40)});
    PERIOD_SLOTS.put(3, new LocalTime[] {LocalTime.of(10, 0), LocalTime.of(10, 45)});
    PERIOD_SLOTS.put(4, new LocalTime[] {LocalTime.of(10, 55), LocalTime.of(11, 40)});
    PERIOD_SLOTS.put(5, new LocalTime[] {LocalTime.of(14, 0), LocalTime.of(14, 45)});
    PERIOD_SLOTS.put(6, new LocalTime[] {LocalTime.of(14, 55), LocalTime.of(15, 40)});
    PERIOD_SLOTS.put(7, new LocalTime[] {LocalTime.of(16, 0), LocalTime.of(16, 45)});
    PERIOD_SLOTS.put(8, new LocalTime[] {LocalTime.of(16, 55), LocalTime.of(17, 40)});
    PERIOD_SLOTS.put(9, new LocalTime[] {LocalTime.of(19, 0), LocalTime.of(19, 45)});
    PERIOD_SLOTS.put(10, new LocalTime[] {LocalTime.of(19, 55), LocalTime.of(20, 40)});
    PERIOD_SLOTS.put(11, new LocalTime[] {LocalTime.of(20, 50), LocalTime.of(21, 35)});
    PERIOD_SLOTS.put(12, new LocalTime[] {LocalTime.of(21, 40), LocalTime.of(22, 20)});
  }

  private CampusScheduleParser() {}

  public static LocalTime getPeriodStart(int period) {
    LocalTime[] slot = PERIOD_SLOTS.get(Math.max(1, Math.min(12, period)));
    return slot != null ? slot[0] : LocalTime.of(8, 0);
  }

  public static LocalTime getPeriodEnd(int period) {
    LocalTime[] slot = PERIOD_SLOTS.get(Math.max(1, Math.min(12, period)));
    return slot != null ? slot[1] : LocalTime.of(9, 40);
  }

  public static List<Map<String, Object>> getPeriodSlotMetadata() {
    List<Map<String, Object>> list = new ArrayList<>();
    for (Map.Entry<Integer, LocalTime[]> e : PERIOD_SLOTS.entrySet()) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("period", e.getKey());
      m.put("start", e.getValue()[0].toString());
      m.put("end", e.getValue()[1].toString());
      list.add(m);
    }
    return list;
  }

  public static int nearestPeriodForStart(LocalTime time) {
    int best = 1;
    long bestDiff = Long.MAX_VALUE;
    for (Map.Entry<Integer, LocalTime[]> e : PERIOD_SLOTS.entrySet()) {
      long diff = Math.abs(java.time.Duration.between(e.getValue()[0], time).toMinutes());
      if (diff < bestDiff) {
        bestDiff = diff;
        best = e.getKey();
      }
    }
    return best;
  }

  public static int nearestPeriodForEnd(LocalTime time) {
    int best = 2;
    long bestDiff = Long.MAX_VALUE;
    for (Map.Entry<Integer, LocalTime[]> e : PERIOD_SLOTS.entrySet()) {
      long diff = Math.abs(java.time.Duration.between(e.getValue()[1], time).toMinutes());
      if (diff < bestDiff) {
        bestDiff = diff;
        best = e.getKey();
      }
    }
    return best;
  }

  public static List<Map<String, Object>> parse(
      String rawText, LocalDate today, LocalDate semesterStartDate, int weeksAhead) {
    if (!StringUtils.hasText(rawText)) {
      return List.of();
    }
    LocalDate baseToday = today == null ? LocalDate.now() : today;
    LocalDate semStart =
        semesterStartDate != null
            ? semesterStartDate
            : baseToday.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    int weeks = Math.max(1, Math.min(weeksAhead, 8));
    String trimmed = rawText.trim();

    // 1. 标准 .ics 课表直通
    if (trimmed.toUpperCase(Locale.ROOT).contains("BEGIN:VCALENDAR")) {
      List<ScheduleCreateRequest> icsItems = IcsCalendarParser.parse(trimmed);
      List<Map<String, Object>> out = new ArrayList<>();
      for (ScheduleCreateRequest s : icsItems) {
        out.add(
            buildItem(
                s.getTitle(),
                detectKind(s.getTitle()),
                "schedule",
                s.getLocation(),
                s.getStartTime(),
                s.getEndTime(),
                s.getRemark(),
                "ICS 课表"));
      }
      return out;
    }

    // 2. WakeUp / 教务 JSON 课表
    if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
      List<Map<String, Object>> jsonOut = tryParseJsonCourses(trimmed, baseToday, semStart, weeks);
      if (!jsonOut.isEmpty()) {
        return jsonOut;
      }
    }

    // 3. 逐行解析学习通作业/考试/周课表文本
    String[] lines = trimmed.replace("\r\n", "\n").replace("\r", "\n").split("\n");
    List<Map<String, Object>> result = new ArrayList<>();
    for (String rawLine : lines) {
      String line = rawLine.trim();
      if (line.length() < 4 || line.startsWith("#") || line.startsWith("//")) {
        continue;
      }
      // 若本行明确包含星期标记（如“周一 第1-2节 ...”或“Mon 1-2 ...”），优先按周期课程表解析，避免被日期正则误抢
      if (!WEEKDAY_PATTERN.matcher(line).find() || FULL_DATE_TIME.matcher(line).find()) {
        Map<String, Object> dated = tryParseDatedLine(line, baseToday);
        if (dated != null) {
          result.add(dated);
          continue;
        }
      }
      // 再检查是否为周期课表行（周一 第1-2节 ...）
      List<Map<String, Object>> weekly = tryParseWeeklyCourseLine(line, baseToday, semStart, weeks);
      if (!weekly.isEmpty()) {
        result.addAll(weekly);
        continue;
      }
      Map<String, Object> fallbackDated = tryParseDatedLine(line, baseToday);
      if (fallbackDated != null) {
        result.add(fallbackDated);
      }
    }
    return result;
  }

  private static Map<String, Object> tryParseDatedLine(String line, LocalDate today) {
    LocalDate date = null;
    LocalTime startClock = null;
    LocalTime endClock = null;

    Matcher mFull = FULL_DATE_TIME.matcher(line);
    if (mFull.find()) {
      try {
        date =
            LocalDate.of(
                Integer.parseInt(mFull.group(1)),
                Integer.parseInt(mFull.group(2)),
                Integer.parseInt(mFull.group(3)));
        startClock = LocalTime.of(Integer.parseInt(mFull.group(4)), Integer.parseInt(mFull.group(5)));
        if (mFull.group(6) != null && mFull.group(7) != null) {
          endClock =
              LocalTime.of(Integer.parseInt(mFull.group(6)), Integer.parseInt(mFull.group(7)));
        }
      } catch (Exception ignored) {
        date = null;
      }
    }

    if (date == null) {
      Matcher mMd = MD_DATE_TIME.matcher(line);
      if (mMd.find()) {
        try {
          int month = Integer.parseInt(mMd.group(1));
          int day = Integer.parseInt(mMd.group(2));
          int year = today.getYear();
          LocalDate candidate = LocalDate.of(year, month, day);
          if (candidate.isBefore(today.minusDays(30))) {
            candidate = candidate.plusYears(1);
          }
          date = candidate;
          startClock = LocalTime.of(Integer.parseInt(mMd.group(3)), Integer.parseInt(mMd.group(4)));
          if (mMd.group(5) != null && mMd.group(6) != null) {
            endClock = LocalTime.of(Integer.parseInt(mMd.group(5)), Integer.parseInt(mMd.group(6)));
          }
        } catch (Exception ignored) {
          date = null;
        }
      }
    }

    if (date == null) {
      Matcher mRel = RELATIVE_DAYS.matcher(line);
      if (mRel.find()) {
        int days = Integer.parseInt(mRel.group(1));
        int hours = mRel.group(2) != null ? Integer.parseInt(mRel.group(2)) : 0;
        LocalDateTime target = today.atTime(23, 59).plusDays(days).plusHours(hours);
        date = target.toLocalDate();
        startClock = LocalTime.of(22, 0);
        endClock = LocalTime.of(23, 59);
      }
    }

    if (date == null || startClock == null) {
      return null;
    }

    String kind = detectKind(line);
    LocalDateTime startDt;
    LocalDateTime endDt;
    if ("homework".equals(kind) && endClock == null) {
      // 学习通作业 DDL：将截止时间作为结束时间，提前 1 小时作为建议完成时段
      endDt = LocalDateTime.of(date, startClock);
      startDt = endDt.minusHours(1);
    } else {
      startDt = LocalDateTime.of(date, startClock);
      endDt =
          endClock != null && endClock.isAfter(startClock)
              ? LocalDateTime.of(date, endClock)
              : startDt.plusHours("exam".equals(kind) ? 2 : 1);
    }

    String location = extractLocation(line);
    String title = extractCleanTitle(line, location);
    String importAs = "homework".equals(kind) ? "both" : "schedule";
    String tag =
        "homework".equals(kind) ? "学习通作业" : ("exam".equals(kind) ? "考试安排" : "校园日程");
    return buildItem(title, kind, importAs, location, startDt, endDt, line, tag);
  }

  private static List<Map<String, Object>> tryParseWeeklyCourseLine(
      String line, LocalDate today, LocalDate semStart, int weeksAhead) {
    Matcher mDay = WEEKDAY_PATTERN.matcher(line);
    if (!mDay.find()) {
      return List.of();
    }
    String dayToken = mDay.group(1) != null ? mDay.group(1) : mDay.group(2);
    DayOfWeek dow = parseDayOfWeek(dayToken);
    if (dow == null) {
      return List.of();
    }

    LocalTime startClock = null;
    LocalTime endClock = null;
    Matcher mTime = TIME_RANGE_PATTERN.matcher(line);
    if (mTime.find()) {
      try {
        startClock = LocalTime.of(Integer.parseInt(mTime.group(1)), Integer.parseInt(mTime.group(2)));
        endClock = LocalTime.of(Integer.parseInt(mTime.group(3)), Integer.parseInt(mTime.group(4)));
      } catch (Exception ignored) {
        startClock = null;
      }
    }
    if (startClock == null) {
      Matcher mPeriod = PERIOD_PATTERN.matcher(line);
      if (mPeriod.find()) {
        int pStart = Integer.parseInt(mPeriod.group(1));
        int pEnd = Integer.parseInt(mPeriod.group(2));
        LocalTime[] sSlot = PERIOD_SLOTS.get(pStart);
        LocalTime[] eSlot = PERIOD_SLOTS.get(pEnd);
        if (sSlot != null && eSlot != null) {
          startClock = sSlot[0];
          endClock = eSlot[1];
        }
      }
    }
    if (startClock == null || endClock == null || !endClock.isAfter(startClock)) {
      return List.of();
    }

    int minWeek = 1;
    int maxWeek = 20;
    Matcher mWr = WEEK_RANGE_PATTERN.matcher(line);
    if (mWr.find()) {
      minWeek = Integer.parseInt(mWr.group(1));
      maxWeek = Integer.parseInt(mWr.group(2));
    }
    boolean oddOnly = line.contains("单周");
    boolean evenOnly = line.contains("双周");

    String location = extractLocation(line);
    String title = extractCleanTitle(line, location);

    LocalDate firstDate = today.with(TemporalAdjusters.nextOrSame(dow));
    List<Map<String, Object>> expanded = new ArrayList<>();
    for (int w = 0; w < weeksAhead; w++) {
      LocalDate targetDate = firstDate.plusWeeks(w);
      long weekIndex = ChronoUnit.WEEKS.between(semStart, targetDate) + 1;
      if (weekIndex >= 1) {
        if (weekIndex < minWeek || weekIndex > maxWeek) continue;
        if (oddOnly && weekIndex % 2 == 0) continue;
        if (evenOnly && weekIndex % 2 != 0) continue;
      }
      expanded.add(
          buildItem(
              title,
              "course",
              "schedule",
              location,
              LocalDateTime.of(targetDate, startClock),
              LocalDateTime.of(targetDate, endClock),
              line,
              "课程表"));
    }
    return expanded;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> tryParseJsonCourses(
      String json, LocalDate today, LocalDate semStart, int weeksAhead) {
    try {
      List<Map<String, Object>> items;
      if (json.startsWith("[")) {
        items = MAPPER.readValue(json, new TypeReference<>() {});
      } else {
        Map<String, Object> root = MAPPER.readValue(json, new TypeReference<>() {});
        Object arr = root.get("courses");
        if (arr == null) arr = root.get("list");
        if (arr == null) arr = root.get("data");
        if (!(arr instanceof List<?>)) return List.of();
        items = (List<Map<String, Object>>) arr;
      }
      List<Map<String, Object>> out = new ArrayList<>();
      for (Map<String, Object> row : items) {
        String name = firstStr(row, "courseName", "name", "title");
        if (!StringUtils.hasText(name)) continue;
        int day = firstInt(row, 0, "day", "weekday", "dayOfWeek");
        int startNode = firstInt(row, 1, "startNode", "startSection");
        int step = firstInt(row, 2, "step", "sectionCount");
        int endNode = firstInt(row, startNode + Math.max(1, step) - 1, "endNode", "endSection");
        String room = firstStr(row, "room", "location", "classroom");
        String teacher = firstStr(row, "teacher", "instructor");
        if (day < 1 || day > 7) continue;
        LocalTime[] sSlot = PERIOD_SLOTS.get(startNode);
        LocalTime[] eSlot = PERIOD_SLOTS.get(endNode);
        if (sSlot == null || eSlot == null) continue;
        DayOfWeek dow = DayOfWeek.of(day);
        LocalDate firstDate = today.with(TemporalAdjusters.nextOrSame(dow));
        for (int w = 0; w < weeksAhead; w++) {
          LocalDate target = firstDate.plusWeeks(w);
          String remark = StringUtils.hasText(teacher) ? "授课教师：" + teacher : "教务课表导入";
          out.add(
              buildItem(
                  name.trim(),
                  "course",
                  "schedule",
                  room,
                  LocalDateTime.of(target, sSlot[0]),
                  LocalDateTime.of(target, eSlot[1]),
                  remark,
                  "JSON课表"));
        }
      }
      return out;
    } catch (Exception e) {
      return List.of();
    }
  }

  private static Map<String, Object> buildItem(
      String title,
      String kind,
      String importAs,
      String location,
      LocalDateTime start,
      LocalDateTime end,
      String remark,
      String sourceTag) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("title", truncate(title, 60));
    map.put("kind", kind);
    map.put("importAs", importAs);
    map.put("location", location == null ? "" : truncate(location, 120));
    map.put("startTime", start.toString());
    map.put("endTime", end.toString());
    map.put("remark", remark == null ? "" : truncate(remark, 300));
    map.put("hardConstraint", "exam".equals(kind) || "course".equals(kind) ? 1 : 0);
    map.put("remindOffsetMinutes", "exam".equals(kind) ? 30 : 15);
    map.put("sourceTag", sourceTag);
    return map;
  }

  private static String detectKind(String text) {
    if (text.contains("考试") || text.contains("考场") || text.contains("答辩") || text.contains("期中") || text.contains("期末")) {
      return "exam";
    }
    if (text.contains("作业")
        || text.contains("实验报告")
        || text.contains("截止")
        || text.contains("未交")
        || text.contains("提交")
        || text.contains("DDL")
        || text.contains("ddl")
        || text.contains("测验")) {
      return "homework";
    }
    return "course";
  }

  private static String extractLocation(String line) {
    Matcher m = LOCATION_PATTERN.matcher(line);
    if (m.find()) {
      return m.group(1).trim();
    }
    Matcher mB = BUILDING_TOKEN.matcher(line);
    if (mB.find()) {
      return mB.group(1).trim();
    }
    Matcher mEn = Pattern.compile("\\b((?:Room|Lab)\\s+[A-Za-z0-9\\-]+|[A-Za-z]\\d{3})\\b", Pattern.CASE_INSENSITIVE).matcher(line);
    if (mEn.find()) {
      return mEn.group(1).trim();
    }
    return "";
  }

  private static String extractCleanTitle(String line, String location) {
    String s = line;
    s = FULL_DATE_TIME.matcher(s).replaceAll(" ");
    s = MD_DATE_TIME.matcher(s).replaceAll(" ");
    s = RELATIVE_DAYS.matcher(s).replaceAll(" ");
    s = TIME_RANGE_PATTERN.matcher(s).replaceAll(" ");
    s = PERIOD_PATTERN.matcher(s).replaceAll(" ");
    s = WEEKDAY_PATTERN.matcher(s).replaceAll(" ");
    s = LOCATION_PATTERN.matcher(s).replaceAll(" ");
    s = s.replaceAll("\\[[^\\]]*周[^\\]]*\\]", " ");
    s = s.replaceAll("\\[\\s*\\d{1,2}\\s*[-~至到]\\s*\\d{1,2}\\s*\\]", " ");
    s = s.replaceAll("\\[\\s*\\]", " ");
    s = s.replaceAll("【[^】]*周[^】]*】", " ");
    s = s.replaceAll("(?:截止时间|截止|未交|已完成|学习通|超星|提醒)[:：]?", " ");
    if (StringUtils.hasText(location)) {
      s = s.replace(location, " ");
    }
    s = s.replaceAll("[\\s|｜]+", " ").trim();
    if (!StringUtils.hasText(s)) {
      Matcher mb = COURSE_BOOK_TITLE.matcher(line);
      if (mb.find()) {
        return mb.group(1).trim();
      }
      return "校园日程";
    }
    return s;
  }

  private static DayOfWeek parseDayOfWeek(String token) {
    if (token == null) return null;
    return switch (token.toLowerCase(Locale.ROOT)) {
      case "一", "1", "mon" -> DayOfWeek.MONDAY;
      case "二", "2", "tue" -> DayOfWeek.TUESDAY;
      case "三", "3", "wed" -> DayOfWeek.WEDNESDAY;
      case "四", "4", "thu" -> DayOfWeek.THURSDAY;
      case "五", "5", "fri" -> DayOfWeek.FRIDAY;
      case "六", "6", "sat" -> DayOfWeek.SATURDAY;
      case "日", "天", "7", "sun" -> DayOfWeek.SUNDAY;
      default -> null;
    };
  }

  private static String firstStr(Map<String, Object> m, String... keys) {
    for (String k : keys) {
      Object v = m.get(k);
      if (v != null && StringUtils.hasText(String.valueOf(v))) {
        return String.valueOf(v);
      }
    }
    return "";
  }

  private static int firstInt(Map<String, Object> m, int def, String... keys) {
    for (String k : keys) {
      Object v = m.get(k);
      if (v instanceof Number n) return n.intValue();
      if (v != null) {
        try {
          return Integer.parseInt(String.valueOf(v).trim());
        } catch (NumberFormatException ignored) {
          // ignore
        }
      }
    }
    return def;
  }

  private static String truncate(String s, int max) {
    if (s == null) return "";
    return s.length() <= max ? s : s.substring(0, max);
  }
}
