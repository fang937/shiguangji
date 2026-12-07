package com.smartschedule.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.config.SmartScheduleProperties;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

/** 待办文本解析：优先调用 DeepSeek 大模型，未配置或失败时使用本地规则兜底 */
@Slf4j
@Service
public class AiParseService {

  private static final Pattern DATE_PATTERN =
      Pattern.compile("(\\d{4})[-/年](\\d{1,2})[-/月](\\d{1,2})日?");
  private static final Pattern MONTH_DAY_PATTERN = Pattern.compile("(\\d{1,2})月(\\d{1,2})日");
  private static final Pattern WEEK_PATTERN = Pattern.compile("(?:周|星期)([一二三四五六日天])");

  /** 阿拉伯数字时间：14:30、3点、下午3点、8时30分 */
  private static final Pattern TIME_PATTERN =
      Pattern.compile("(\\d{1,2})\\s*[:：点时]\\s*(\\d{1,2}|半)?");

  /** 中文数字时间：三点、下午三点半、晚上八点 */
  private static final Pattern CN_TIME_PATTERN =
      Pattern.compile("([零一二三四五六七八九十两]{1,3})\\s*[点时]\\s*(半|[零一二三四五六七八九十]{1,3})?");

  private static final Pattern LOCATION_PATTERN =
      Pattern.compile("(?:在|地点[:：])([\\u4e00-\\u9fa5A-Za-z0-9\\-]{2,18})");

  /** 常见场所词，通知文本往往不带“在”前缀，靠词表兜底识别 */
  private static final List<String> PLACE_KEYWORDS =
      List.of(
          "大学生活动中心", "活动中心", "会议中心", "菜鸟驿站", "快递柜", "快递站", "图书馆", "教学楼", "行政楼", "实验楼", "实训楼", "自习室",
          "报告厅", "会议室", "体育馆", "体育场", "篮球场", "操场", "食堂", "宿舍", "驿站", "咖啡厅", "医院", "机场", "火车站",
          "地铁站", "公交站", "教室", "礼堂", "超市", "银行", "营业厅", "校门口", "公司", "机房", "实验室", "北门", "南门", "东门",
          "西门");

  private static final String CN_DIGITS = "零一二三四五六七八九";

  private static final String SYSTEM_PROMPT =
      """
      你是待办事项信息抽取助手。请从用户文本中抽取结构化待办，只输出 JSON，不要输出任何解释。
      JSON 字段：
      - title: 简洁的待办标题
      - description: 补充说明，没有则为空字符串
      - location: 地点，没有则为空字符串
      - startTime: 开始时间，格式 yyyy-MM-dd HH:mm:ss，没有则为空字符串
      - deadline: 截止时间，格式 yyyy-MM-dd HH:mm:ss，没有则为空字符串
      - tag: 只能从 学习/生活/工作/出行 中选一个
      - eventType: 会议/快递/课程/预约/缴费/面试/订票/其他
      - confidence: high 或 low（信息是否足够明确）
      """;

  private final RestTemplate restTemplate;
  private final ObjectMapper objectMapper;
  private final SmartScheduleProperties properties;

  public AiParseService(
      RestTemplate restTemplate, ObjectMapper objectMapper, SmartScheduleProperties properties) {
    this.restTemplate = restTemplate;
    this.objectMapper = objectMapper;
    this.properties = properties;
  }

  public ParsedTodo parse(String text) {
    ParsedTodo parsed = null;
    if (StringUtils.hasText(properties.getAi().getDeepseek().getApiKey())) {
      parsed = parseByDeepSeek(text);
    } else {
      log.debug("未配置 DeepSeek API Key，使用本地规则解析");
    }
    if (parsed == null || !StringUtils.hasText(parsed.getTitle())) {
      parsed = parseByRule(text);
    }
    return parsed;
  }

  private ParsedTodo parseByDeepSeek(String text) {
    try {
      SmartScheduleProperties.Deepseek deepseek = properties.getAi().getDeepseek();
      Map<String, Object> payload = new LinkedHashMap<>();
      payload.put("model", deepseek.getModel());
      payload.put("temperature", 0.1);
      payload.put("response_format", Map.of("type", "json_object"));
      payload.put(
          "messages",
          List.of(
              Map.of("role", "system", "content", SYSTEM_PROMPT),
              Map.of("role", "user", "content", text)));

      HttpHeaders headers = new HttpHeaders();
      headers.setContentType(MediaType.APPLICATION_JSON);
      headers.setBearerAuth(deepseek.getApiKey());
      HttpEntity<String> entity =
          new HttpEntity<>(objectMapper.writeValueAsString(payload), headers);

      String url = deepseek.getBaseUrl() + "/chat/completions";
      String response = restTemplate.postForObject(url, entity, String.class);
      if (!StringUtils.hasText(response)) {
        return null;
      }
      JsonNode root = objectMapper.readTree(response);
      String content = root.path("choices").path(0).path("message").path("content").asText("");
      if (!StringUtils.hasText(content)) {
        return null;
      }
      JsonNode node = objectMapper.readTree(content);

      ParsedTodo parsed = new ParsedTodo();
      parsed.setTitle(node.path("title").asText(""));
      parsed.setDescription(node.path("description").asText(""));
      parsed.setLocation(node.path("location").asText(""));
      parsed.setStartTime(parseDateTime(node.path("startTime").asText("")));
      parsed.setDeadline(parseDateTime(node.path("deadline").asText("")));
      parsed.setTag(normalizeTag(node.path("tag").asText("")));
      parsed.setEventType(node.path("eventType").asText("其他"));
      boolean high = "high".equalsIgnoreCase(node.path("confidence").asText("low"));
      parsed.setConfidence(high ? 1 : 2);
      parsed.setScore(high ? 0.9 : 0.45);
      return parsed;
    } catch (Exception e) {
      log.warn("DeepSeek 解析失败，回退本地规则: {}", e.getMessage());
      return null;
    }
  }

  /** 本地规则兜底解析 */
  private ParsedTodo parseByRule(String text) {
    ParsedTodo parsed = new ParsedTodo();
    parsed.setTitle(buildTitle(text));
    parsed.setDescription(text);
    parsed.setLocation(detectLocation(text));
    parsed.setTag(detectTag(text));
    parsed.setEventType(detectEventType(text));

    LocalDateTime time = detectTime(text);
    parsed.setStartTime(time);
    parsed.setDeadline(time);

    boolean confident = time != null && StringUtils.hasText(parsed.getLocation());
    parsed.setConfidence(confident ? 1 : 2);
    parsed.setScore(confident ? 0.85 : 0.4);
    return parsed;
  }

  private String buildTitle(String text) {
    String trimmed = text.trim().replaceAll("\\s+", " ");
    // 去掉开头的时间/日期描述，标题更干净（原始文本仍完整保留在描述中）
    for (int i = 0; i < 3; i++) {
      String before = trimmed;
      trimmed =
          trimmed.replaceFirst(
              "^(今天|明天|后天|大后天|今晚|明晚|今早|明早|本周|下周|这周|周[一二三四五六日天]|星期[一二三四五六日天])\\s*", "");
      trimmed =
          trimmed.replaceFirst(
              "^(凌晨|早上|上午|中午|下午|傍晚|晚上)?\\s*(\\d{1,2}|[零一二三四五六七八九十两]{1,3})\\s*[:：点时]\\s*(\\d{1,2}|半|[零一二三四五六七八九十]{1,3})?\\s*分?\\s*",
              "");
      trimmed = trimmed.replaceFirst("^(在|于)\\s*", "");
      if (before.equals(trimmed)) {
        break;
      }
    }
    int cut = trimmed.length();
    for (char c : new char[] {'，', ',', '。', ';', '；'}) {
      int idx = trimmed.indexOf(c);
      if (idx > 0 && idx < cut) {
        cut = idx;
      }
    }
    String title = trimmed.substring(0, Math.min(cut, 30)).trim();
    return StringUtils.hasText(title) ? title : "新待办";
  }

  private String detectLocation(String text) {
    // 1) 场所词表命中（无需“在”前缀），并拼接楼层/房间号
    int bestIndex = Integer.MAX_VALUE;
    String bestPlace = null;
    for (String keyword : PLACE_KEYWORDS) {
      int idx = text.indexOf(keyword);
      if (idx >= 0 && idx < bestIndex) {
        bestIndex = idx;
        bestPlace = keyword;
      }
    }
    if (bestPlace != null) {
      int end = bestIndex + bestPlace.length();
      String tail = text.substring(end);
      Matcher detail =
          Pattern.compile("^([0-9A-Za-z一二三四五六七八九十]{1,6}(?:楼|层|室|号|栋|座)?)").matcher(tail);
      String place = bestPlace;
      if (detail.find()) {
        place = place + detail.group(1);
      }
      return place;
    }
    // 2) “在 xx” 句式兜底，裁掉后面的动词短语
    Matcher matcher = LOCATION_PATTERN.matcher(text);
    if (!matcher.find()) {
      return null;
    }
    String location =
        matcher.group(1).replaceAll("(开会|上课|取件|取货|讨论|面试|集合|报到|签到|办理|参加|进行|上课|考试)$", "").trim();
    return StringUtils.hasText(location) ? location : null;
  }

  private LocalDateTime detectTime(String text) {
    LocalDate today = LocalDate.now();
    LocalDate date = null;
    if (text.contains("后天")) {
      date = today.plusDays(2);
    } else if (text.contains("明天") || text.contains("明早") || text.contains("明晚")) {
      date = today.plusDays(1);
    } else if (text.contains("今天") || text.contains("今晚") || text.contains("今早")) {
      date = today;
    }

    Matcher dateMatcher = DATE_PATTERN.matcher(text);
    if (dateMatcher.find()) {
      date = safeDate(dateMatcher.group(1), dateMatcher.group(2), dateMatcher.group(3));
    } else {
      Matcher monthDayMatcher = MONTH_DAY_PATTERN.matcher(text);
      if (monthDayMatcher.find()) {
        date =
            safeDate(
                String.valueOf(today.getYear()),
                monthDayMatcher.group(1),
                monthDayMatcher.group(2));
      }
    }

    if (date == null) {
      Matcher weekMatcher = WEEK_PATTERN.matcher(text);
      if (weekMatcher.find()) {
        int target =
            switch (weekMatcher.group(1)) {
              case "一" -> 1;
              case "二" -> 2;
              case "三" -> 3;
              case "四" -> 4;
              case "五" -> 5;
              case "六" -> 6;
              default -> 7;
            };
        int diff = (target - today.getDayOfWeek().getValue() + 7) % 7;
        date = today.plusDays(diff);
      }
    }

    // 优先取位置最靠前的时间描述，数字与中文数字都支持
    Integer hour = null;
    int minute = 0;
    int matchedIndex = Integer.MAX_VALUE;

    Matcher timeMatcher = TIME_PATTERN.matcher(text);
    if (timeMatcher.find()) {
      hour = parseIntOrNull(timeMatcher.group(1));
      minute = "半".equals(timeMatcher.group(2)) ? 30 : parseIntOrDefault(timeMatcher.group(2), 0);
      matchedIndex = timeMatcher.start();
    }
    Matcher cnMatcher = CN_TIME_PATTERN.matcher(text);
    if (cnMatcher.find() && cnMatcher.start() < matchedIndex) {
      hour = cnToInt(cnMatcher.group(1));
      minute =
          "半".equals(cnMatcher.group(2))
              ? 30
              : (cnMatcher.group(2) == null ? 0 : cnToInt(cnMatcher.group(2)));
    }
    if (hour != null) {
      boolean afternoon = containsAny(text, "下午", "晚上", "傍晚", "今晚", "明晚", "夜间");
      boolean noon = text.contains("中午") || text.contains("正午");
      if ((afternoon || noon) && hour < 12) {
        hour += 12;
      }
      if (hour > 23) {
        hour = 23;
      }
    }
    if (date == null && hour == null) {
      return null;
    }
    LocalDate finalDate = date == null ? today : date;
    int finalHour = hour == null ? 9 : hour;
    int finalMinute = Math.min(Math.max(minute, 0), 59);
    return LocalDateTime.of(finalDate, LocalTime.of(finalHour, finalMinute));
  }

  /** 中文数字转整数：三 / 十 / 十一 / 二十 / 两 */
  private int cnToInt(String value) {
    if (!StringUtils.hasText(value)) {
      return -1;
    }
    String s = value.replace("两", "二").trim();
    int tenIndex = s.indexOf('十');
    if (tenIndex >= 0) {
      String left = s.substring(0, tenIndex);
      String right = s.substring(tenIndex + 1);
      int tens = left.isEmpty() ? 1 : singleDigit(left);
      int ones = right.isEmpty() ? 0 : singleDigit(right);
      return tens < 0 || ones < 0 ? -1 : tens * 10 + ones;
    }
    return singleDigit(s);
  }

  private int singleDigit(String s) {
    if (!StringUtils.hasText(s)) {
      return -1;
    }
    char c = s.charAt(0);
    if (c >= '0' && c <= '9') {
      return c - '0';
    }
    int idx = CN_DIGITS.indexOf(c);
    return idx >= 0 ? idx : -1;
  }

  private Integer parseIntOrNull(String value) {
    if (!StringUtils.hasText(value)) {
      return null;
    }
    try {
      return Integer.parseInt(value.trim());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private int parseIntOrDefault(String value, int defaultValue) {
    Integer parsed = parseIntOrNull(value);
    return parsed == null ? defaultValue : parsed;
  }

  private LocalDate safeDate(String year, String month, String day) {
    try {
      return LocalDate.of(Integer.parseInt(year), Integer.parseInt(month), Integer.parseInt(day));
    } catch (Exception e) {
      return null;
    }
  }

  private String detectTag(String text) {
    // 明确的办公场景优先，避免“项目讨论”类校园场景被误判为工作
    if (containsAny(text, "会议", "开会", "汇报", "面试", "评审", "加班", "客户", "述职", "周会", "答辩")) {
      return "工作";
    }
    if (containsAny(
        text, "作业", "考试", "课程", "上课", "学习", "复习", "讲座", "论文", "图书馆", "自习", "大创", "实验", "社团", "选课",
        "教务")) {
      return "学习";
    }
    if (containsAny(text, "航班", "机场", "火车", "高铁", "酒店", "出差", "取票", "车站", "地铁", "打车")) {
      return "出行";
    }
    return "生活";
  }

  private String detectEventType(String text) {
    if (containsAny(text, "会议", "开会")) {
      return "会议";
    }
    if (containsAny(text, "快递", "取件")) {
      return "快递";
    }
    if (containsAny(text, "课程", "上课", "讲座")) {
      return "课程";
    }
    if (containsAny(text, "预约", "挂号", "看诊")) {
      return "预约";
    }
    if (containsAny(text, "缴费", "交费", "付款")) {
      return "缴费";
    }
    if (text.contains("面试")) {
      return "面试";
    }
    if (containsAny(text, "订票", "车票", "机票")) {
      return "订票";
    }
    return "其他";
  }

  private String normalizeTag(String tag) {
    if (containsAny(tag, "学习", "生活", "工作", "出行")) {
      return tag.trim();
    }
    return "生活";
  }

  private boolean containsAny(String text, String... keywords) {
    if (text == null) {
      return false;
    }
    for (String keyword : keywords) {
      if (text.contains(keyword)) {
        return true;
      }
    }
    return false;
  }

  private LocalDateTime parseDateTime(String value) {
    if (!StringUtils.hasText(value) || "null".equalsIgnoreCase(value)) {
      return null;
    }
    String[] dateTimePatterns = {
      "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd HH:mm"
    };
    for (String pattern : dateTimePatterns) {
      try {
        return LocalDateTime.parse(value.trim(), DateTimeFormatter.ofPattern(pattern));
      } catch (Exception ignored) {
        // try next
      }
    }
    try {
      return LocalDate.parse(value.trim(), DateTimeFormatter.ISO_LOCAL_DATE).atTime(9, 0);
    } catch (Exception ignored) {
      return null;
    }
  }
}
