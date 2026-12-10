package com.smartschedule.util;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import lombok.extern.slf4j.Slf4j;

/** 轻量 RRule 解析器，支持 FREQ / INTERVAL / BYDAY / BYMONTHDAY / COUNT / UNTIL 用于周期性待办推算未来实例（如每周三晚自习） */
@Slf4j
public final class RRuleUtil {

  private static final DateTimeFormatter UNTIL_FORMATTER =
      DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");

  private RRuleUtil() {}

  /** 根据规则生成 start 之后（不含 start 本身）的周期时间点 */
  public static List<LocalDateTime> generate(String rule, LocalDateTime start, int limit) {
    List<LocalDateTime> result = new ArrayList<>();
    if (rule == null || rule.isBlank() || start == null || limit <= 0) {
      return result;
    }
    Map<String, String> params = parse(rule);
    String freq = params.getOrDefault("FREQ", "WEEKLY").toUpperCase();
    int interval = Math.max(1, parseInt(params.get("INTERVAL"), 1));
    int count = Math.min(parseInt(params.get("COUNT"), limit), limit);
    LocalDateTime until = parseUntil(params.get("UNTIL"));
    Set<DayOfWeek> byDay = parseByDay(params.get("BYDAY"));
    if (byDay.isEmpty()) {
      byDay = EnumSet.of(start.getDayOfWeek());
    }
    Set<Integer> byMonthDay = parseByMonthDay(params.get("BYMONTHDAY"));

    LocalDate baseDate = start.toLocalDate();
    for (int offset = 1; offset <= 730 && result.size() < count; offset++) {
      LocalDate day = baseDate.plusDays(offset);
      LocalDateTime candidate = LocalDateTime.of(day, start.toLocalTime());
      if (until != null && candidate.isAfter(until)) {
        break;
      }
      if (matches(freq, interval, byDay, byMonthDay, baseDate, day)) {
        result.add(candidate);
      }
    }
    return result;
  }

  private static boolean matches(
      String freq,
      int interval,
      Set<DayOfWeek> byDay,
      Set<Integer> byMonthDay,
      LocalDate base,
      LocalDate day) {
    switch (freq) {
      case "DAILY":
        return ChronoUnit.DAYS.between(base, day) % interval == 0;
      case "WEEKLY":
        {
          LocalDate baseMonday = base.with(DayOfWeek.MONDAY);
          LocalDate dayMonday = day.with(DayOfWeek.MONDAY);
          long weeks = ChronoUnit.WEEKS.between(baseMonday, dayMonday);
          return weeks % interval == 0 && byDay.contains(day.getDayOfWeek());
        }
      case "MONTHLY":
        {
          long months = ChronoUnit.MONTHS.between(base.withDayOfMonth(1), day.withDayOfMonth(1));
          if (months % interval != 0) {
            return false;
          }
          // 指定了 BYMONTHDAY 时按「每月这些号」匹配，否则沿用起始日的号数
          return byMonthDay.isEmpty()
              ? day.getDayOfMonth() == base.getDayOfMonth()
              : byMonthDay.contains(day.getDayOfMonth());
        }
      case "YEARLY":
        {
          long years = ChronoUnit.YEARS.between(base, day);
          return years % interval == 0
              && day.getMonth() == base.getMonth()
              && day.getDayOfMonth() == base.getDayOfMonth();
        }
      default:
        return false;
    }
  }

  private static Map<String, String> parse(String rule) {
    Map<String, String> params = new HashMap<>();
    for (String part : rule.split(";")) {
      int idx = part.indexOf('=');
      if (idx > 0) {
        params.put(part.substring(0, idx).trim().toUpperCase(), part.substring(idx + 1).trim());
      }
    }
    return params;
  }

  private static Set<DayOfWeek> parseByDay(String value) {
    Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
    if (value == null || value.isBlank()) {
      return days;
    }
    for (String item : value.split(",")) {
      String day = item.trim().toUpperCase();
      // 兼容 1MO / +1MO 等带序号的写法
      if (day.length() > 2) {
        day = day.substring(day.length() - 2);
      }
      switch (day) {
        case "MO" -> days.add(DayOfWeek.MONDAY);
        case "TU" -> days.add(DayOfWeek.TUESDAY);
        case "WE" -> days.add(DayOfWeek.WEDNESDAY);
        case "TH" -> days.add(DayOfWeek.THURSDAY);
        case "FR" -> days.add(DayOfWeek.FRIDAY);
        case "SA" -> days.add(DayOfWeek.SATURDAY);
        case "SU" -> days.add(DayOfWeek.SUNDAY);
        default -> log.debug("忽略未知 BYDAY: {}", item);
      }
    }
    return days;
  }

  private static Set<Integer> parseByMonthDay(String value) {
    Set<Integer> days = new TreeSet<>();
    if (value == null || value.isBlank()) {
      return days;
    }
    for (String item : value.split(",")) {
      try {
        int day = Integer.parseInt(item.trim());
        if (day >= 1 && day <= 31) {
          days.add(day);
        }
      } catch (NumberFormatException e) {
        log.debug("忽略非法 BYMONTHDAY: {}", item);
      }
    }
    return days;
  }

  private static LocalDateTime parseUntil(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      if (value.contains("T")) {
        return LocalDateTime.parse(value, UNTIL_FORMATTER);
      }
      return LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE).atTime(23, 59, 59);
    } catch (Exception e) {
      log.debug("UNTIL 解析失败: {}", value);
      return null;
    }
  }

  private static int parseInt(String value, int defaultValue) {
    if (value == null || value.isBlank()) {
      return defaultValue;
    }
    try {
      return Integer.parseInt(value.trim());
    } catch (NumberFormatException e) {
      return defaultValue;
    }
  }
}
