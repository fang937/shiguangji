package com.smartschedule.util;

import com.smartschedule.dto.ScheduleCreateRequest;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.util.StringUtils;

/**
 * RFC 5545 标准 iCalendar（.ics）解析工具：
 * 兼容 Apple 日历、华为/小米/OPPO/vivo 日历导出、钉钉、飞书、企业微信、Outlook、Google Calendar 与教务课表。
 */
public final class IcsCalendarParser {

  private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Shanghai");
  private static final DateTimeFormatter BASIC_DATE_TIME =
      DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
  private static final DateTimeFormatter BASIC_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

  private IcsCalendarParser() {}

  public static List<ScheduleCreateRequest> parse(String rawContent) {
    if (!StringUtils.hasText(rawContent)) {
      return List.of();
    }
    List<String> lines = unfoldLines(rawContent);
    List<ScheduleCreateRequest> result = new ArrayList<>();
    boolean inEvent = false;
    Map<String, String> props = new LinkedHashMap<>();

    for (String line : lines) {
      String trimmed = line.trim();
      if ("BEGIN:VEVENT".equalsIgnoreCase(trimmed)) {
        inEvent = true;
        props.clear();
        continue;
      }
      if ("END:VEVENT".equalsIgnoreCase(trimmed)) {
        if (inEvent) {
          ScheduleCreateRequest item = toScheduleRequest(props);
          if (item != null) {
            result.add(item);
          }
        }
        inEvent = false;
        props.clear();
        continue;
      }
      if (!inEvent || trimmed.isEmpty()) {
        continue;
      }
      int colonIdx = line.indexOf(':');
      if (colonIdx <= 0) {
        continue;
      }
      String left = line.substring(0, colonIdx).trim();
      String value = line.substring(colonIdx + 1).trim();
      String upperLeft = left.toUpperCase(Locale.ROOT);
      int semiIdx = upperLeft.indexOf(';');
      String key = semiIdx >= 0 ? upperLeft.substring(0, semiIdx) : upperLeft;
      String params = semiIdx >= 0 ? left.substring(semiIdx + 1) : "";
      if (!props.containsKey(key)) {
        props.put(key, value);
        if (StringUtils.hasText(params)) {
          props.put(key + "_PARAMS", params);
        }
      }
    }
    return result;
  }

  /** RFC 5545 折行还原：CRLF/LF 后紧跟空格或 Tab 视为上一行续行 */
  private static List<String> unfoldLines(String raw) {
    String normalized = raw.replace("\r\n", "\n").replace("\r", "\n");
    String[] split = normalized.split("\n");
    List<String> lines = new ArrayList<>(split.length);
    for (String s : split) {
      if ((s.startsWith(" ") || s.startsWith("\t")) && !lines.isEmpty()) {
        int last = lines.size() - 1;
        lines.set(last, lines.get(last) + s.substring(1));
      } else {
        lines.add(s);
      }
    }
    return lines;
  }

  private static ScheduleCreateRequest toScheduleRequest(Map<String, String> props) {
    String dtStartRaw = props.get("DTSTART");
    if (!StringUtils.hasText(dtStartRaw)) {
      return null;
    }
    String startParams = props.getOrDefault("DTSTART_PARAMS", "");
    boolean isAllDay = isDateOnly(dtStartRaw, startParams);
    LocalDateTime start = parseDateTime(dtStartRaw, startParams, false);
    if (start == null) {
      return null;
    }

    LocalDateTime end = null;
    String dtEndRaw = props.get("DTEND");
    if (StringUtils.hasText(dtEndRaw)) {
      String endParams = props.getOrDefault("DTEND_PARAMS", "");
      end = parseDateTime(dtEndRaw, endParams, isAllDay);
    } else if (StringUtils.hasText(props.get("DURATION"))) {
      Duration dur = parseDuration(props.get("DURATION"));
      if (dur != null && !dur.isZero() && !dur.isNegative()) {
        end = start.plus(dur);
      }
    }

    if (isAllDay) {
      // 全天事件默认映射为 09:00 ~ 18:00，避免 00:00 跨天导致行程视图异常
      LocalDate startDate = start.toLocalDate();
      start = startDate.atTime(9, 0);
      if (end == null || !end.isAfter(start)) {
        end = startDate.atTime(18, 0);
      }
    } else if (end == null || !end.isAfter(start)) {
      end = start.plusHours(1);
    }

    String title = unescapeText(props.get("SUMMARY"));
    if (!StringUtils.hasText(title)) {
      title = "日历导入行程";
    }
    String location = unescapeText(props.get("LOCATION"));
    String desc = unescapeText(props.get("DESCRIPTION"));

    ScheduleCreateRequest req = new ScheduleCreateRequest();
    req.setTitle(truncate(title.trim(), 60));
    if (StringUtils.hasText(location)) {
      req.setLocation(truncate(location.trim(), 120));
    }
    if (StringUtils.hasText(desc)) {
      req.setRemark(truncate(desc.trim(), 400));
    }
    req.setStartTime(start);
    req.setEndTime(end);
    req.setSource(4);
    req.setHardConstraint(0);
    req.setRemindOffsetMinutes(15);
    return req;
  }

  private static boolean isDateOnly(String value, String params) {
    return params.toUpperCase(Locale.ROOT).contains("VALUE=DATE")
        || value.trim().matches("\\d{8}");
  }

  private static LocalDateTime parseDateTime(String raw, String params, boolean isEndAllDay) {
    String val = raw.trim();
    try {
      if (val.matches("\\d{8}")) {
        LocalDate d = LocalDate.parse(val, BASIC_DATE);
        if (isEndAllDay) {
          // RFC 5545 中全天事件 DTEND 为排他次日，回退 1 天到当天 18:00
          return d.minusDays(1).atTime(18, 0);
        }
        return d.atStartOfDay();
      }
      if (val.endsWith("Z") || val.endsWith("z")) {
        String core = val.substring(0, val.length() - 1);
        LocalDateTime utc = LocalDateTime.parse(core, BASIC_DATE_TIME);
        Instant instant = utc.atZone(ZoneId.of("UTC")).toInstant();
        return LocalDateTime.ofInstant(instant, DEFAULT_ZONE);
      }
      if (val.length() >= 15 && val.charAt(8) == 'T') {
        LocalDateTime ldt = LocalDateTime.parse(val.substring(0, 15), BASIC_DATE_TIME);
        ZoneId srcZone = extractTzid(params);
        if (srcZone != null && !srcZone.equals(DEFAULT_ZONE)) {
          ZonedDateTime zdt = ldt.atZone(srcZone).withZoneSameInstant(DEFAULT_ZONE);
          return zdt.toLocalDateTime();
        }
        return ldt;
      }
      // ISO-8601 兜底
      return LocalDateTime.parse(val);
    } catch (Exception e) {
      return null;
    }
  }

  private static ZoneId extractTzid(String params) {
    if (!StringUtils.hasText(params)) {
      return null;
    }
    for (String part : params.split(";")) {
      String trimmed = part.trim();
      if (trimmed.toUpperCase(Locale.ROOT).startsWith("TZID=")) {
        String tz = trimmed.substring(5).replace("\"", "").trim();
        try {
          return ZoneId.of(tz);
        } catch (Exception ignored) {
          if (tz.contains("China") || tz.contains("Beijing") || tz.contains("Shanghai")) {
            return DEFAULT_ZONE;
          }
        }
      }
    }
    return null;
  }

  private static Duration parseDuration(String raw) {
    try {
      return Duration.parse(raw.trim());
    } catch (Exception e) {
      return null;
    }
  }

  private static String unescapeText(String value) {
    if (value == null) {
      return "";
    }
    return value
        .replace("\\n", "\n")
        .replace("\\N", "\n")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\");
  }

  private static String truncate(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max);
  }
}
