package com.smartschedule.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.common.BusinessException;
import com.smartschedule.config.SmartScheduleProperties;
import com.smartschedule.util.TimetableDocumentParser;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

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

  /** 时间段：9点到11点、9:00-11:30、下午2点半至4点、上午八点到十点半 */
  private static final Pattern TIME_RANGE_PATTERN =
      Pattern.compile(
          "(凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|明晚|夜间)?\\s*"
              + "(\\d{1,2}|[零一二三四五六七八九十两]{1,3})\\s*([:：点时])\\s*(\\d{1,2}|半|[零一二三四五六七八九十]{1,3})?\\s*分?\\s*"
              + "(?:到|至|-|—|~|～)\\s*"
              + "(凌晨|早上|上午|中午|下午|傍晚|晚上|今晚|明晚|夜间)?\\s*"
              + "(\\d{1,2}|[零一二三四五六七八九十两]{1,3})\\s*([:：点时])\\s*(\\d{1,2}|半|[零一二三四五六七八九十]{1,3})?\\s*分?");

  /** 分句时识别的日期/时间起始线索 */
  private static final Pattern DATE_TIME_START_CUE =
      Pattern.compile(
          "^\\s*(?:今天|明天|后天|大后天|今晚|明晚|今早|明早|本周|下周|这周|周[一二三四五六日天]|星期[一二三四五六日天]"
              + "|\\d{4}[-/年]\\d{1,2}[-/月]\\d{1,2}日?|\\d{1,2}月\\d{1,2}日"
              + "|凌晨|早上|上午|中午|下午|傍晚|晚上|夜间"
              + "|\\d{1,2}\\s*[:：点时]|[零一二三四五六七八九十两]{1,3}\\s*[点时])");

  /** 显式日期线索，用于判断是否需要继承上一条日期 */
  private static final Pattern EXPLICIT_DATE_CUE =
      Pattern.compile(
          "(今天|明天|后天|大后天|今晚|明晚|今早|明早|本周|下周|这周|周[一二三四五六日天]|星期[一二三四五六日天]"
              + "|\\d{4}[-/年]\\d{1,2}[-/月]\\d{1,2}日?|\\d{1,2}月\\d{1,2}日)");

  private static final Pattern CLAUSE_CONNECTOR_SPLIT =
      Pattern.compile(
          "(?:[\\r\\n。；;!！]+|(?:^|[，,、\\s]+)(?:第[一二三四五六七八九十]+(?:条|个|项)?[：:、\\s]*|\\d+[.、)）]\\s*)|[，,]?\\s*(?:然后|接着|还有|另外|以及|顺便|再然后|紧接着)\\s*)");

  private static final Pattern LOCATION_PATTERN =
      Pattern.compile("(?:在|地点[:：])\\s*([\\u4e00-\\u9fa5A-Za-z0-9\\-]{2,18})");

  /** 常见场所词，通知文本往往不带“在”前缀，靠词表兜底识别 */
  private static final List<String> PLACE_KEYWORDS =
      List.of(
          "大学生活动中心", "学生活动中心", "活动中心", "会议中心", "菜鸟驿站", "快递柜", "快递站", "图书馆", "教学楼", "行政楼", "实验楼", "实训楼", "综合楼", "主楼", "自习室",
          "报告厅", "会议室", "体育馆", "体育场", "篮球场", "操场", "食堂", "宿舍", "驿站", "咖啡厅", "医院", "机场", "火车站",
          "地铁站", "公交站", "教室", "礼堂", "超市", "银行", "营业厅", "校门口", "公司", "机房", "实验室", "北门", "南门", "东门",
          "西门", "腾讯会议", "训练馆", "游泳馆");

  /** 截止时间的后置提示词，如「截止时间明天12点」 */
  private static final List<String> DEADLINE_AFTER_CUES =
      List.of("截止时间", "截止日期", "报名截止时间", "报名截止", "截止到", "截止至", "截至", "deadline", "截止");

  /** 截止时间的前置提示词，如「周五下午5点前提交」 */
  private static final List<String> DEADLINE_BEFORE_CUES =
      List.of("之前提交", "之前完成", "之前交", "之前截止", "前提交", "前完成", "前交", "前截止", "以前");

  private static final String CN_DIGITS = "零一二三四五六七八九";

  private static final String SYSTEM_PROMPT =
      """
      你是待办事项信息抽取助手。请从用户文本中抽取结构化待办，只输出 JSON，不要输出任何解释。
      JSON 字段：
      - title: 简洁的待办标题
      - description: 补充说明，没有则为空字符串
      - location: 地点，没有则为空字符串
      - startTime: 开始时间，格式 yyyy-MM-dd HH:mm:ss，没有则为空字符串
      - endTime: 结束时间，格式 yyyy-MM-dd HH:mm:ss，如果是时间段则填写，没有则为空字符串
      - deadline: 截止时间，格式 yyyy-MM-dd HH:mm:ss，没有则为空字符串
      - tag: 只能从 学习/生活/工作/出行 中选一个
      - eventType: 会议/课程安排/快递/预约/缴费/面试/订票/其他
      - confidence: high 或 low（信息是否足够明确）
      """;

  private static final String BATCH_SYSTEM_PROMPT =
      """
      你是多条日程与待办抽取助手。用户可能一次说出或粘贴多条日程（如语音连续录入）。
      请拆分出每一条独立事项，只输出合法 JSON 对象，格式为 {"items": [ ... ]}，不要输出解释。
      每个数组元素字段：
      - title: 简洁标题
      - description: 原文摘要或补充说明
      - location: 地点，没有则为空字符串
      - startTime: 开始时间，格式 yyyy-MM-dd HH:mm:ss，没有则为空字符串
      - endTime: 结束时间，格式 yyyy-MM-dd HH:mm:ss，没有则为空字符串
      - deadline: 截止时间，格式 yyyy-MM-dd HH:mm:ss，没有则为空字符串
      - tag: 只能从 学习/生活/工作/出行 中选一个
      - eventType: 会议/课程安排/快递/预约/缴费/面试/订票/其他
      - confidence: high 或 low
      如果某条只提到时间（如"下午3点"）未提日期，请结合上一条的日期进行合理继承。
      """;

  private static final String TIMETABLE_OCR_PROMPT =
      """
      你是大学教务课表结构化抽取助手。用户会给你一份由 PP-OCR 识别出的课程表（HTML 表格、Markdown 表格或纯文本，常见于正方/强智/青果/树维教务系统 PDF 或截图）。
      请提取其中所有课程，只输出合法 JSON 对象，格式为 {"courses": [ ... ]}，不要输出任何解释。
      要求：
      1. 去掉课程名中的 ★/☆/◇ 以及 /校区、/场地、/教师、/教学班、/考核方式、/学分 等冗长后缀，只保留干净准确的课程名（顺便修正明显 OCR 错字，如「高散数学」->「离散数学」）。
      2. 若同一单元格内包含多门课（如按学分分隔或不同周次段），必须拆成多条独立对象。
      3. 注意按周一到周日（1-7）的网格列位置准确还原 dayOfWeek；若 OCR 表头漏掉某一天（例如漏了星期三）或把课程错挤进表头行，请结合 7 列课程表结构还原正确的星期。
      4. 每条对象字段：
         - courseName: 干净课程名（必填）
         - teacher: 授课教师（没有则为空字符串）
         - location: 上课地点/场地/教室（可含校区与教室，没有则为空字符串）
         - dayOfWeek: 星期几，整数 1-7（周一=1 ... 周日=7）
         - startPeriod: 开始节次，整数 1-12（优先看「(1-2节)」「(3-5节)」等显式标注）
         - endPeriod: 结束节次，整数 1-12（>= startPeriod）
         - startWeek: 开始周次，整数 1-25（如「1-2周,4-16周」取 1，单周「第4周」取 4，默认 1）
         - endWeek: 结束周次，整数 1-25（如「1-2周,4-16周」取 16，「第4周」取 4，默认 16）
         - weekParity: 0=每周, 1=单周, 2=双周（仅明确标注全单或全双时填 1/2，否则 0）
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
      parsed = parseByRule(text, null);
    }
    return parsed;
  }

  /** 批量解析多条日程/待办（支持长文本、语音连续录入、日期继承、时间段提取） */
  public List<ParsedTodo> parseBatch(String text) {
    if (!StringUtils.hasText(text)) {
      return List.of();
    }
    if (StringUtils.hasText(properties.getAi().getDeepseek().getApiKey())) {
      List<ParsedTodo> aiItems = parseBatchByDeepSeek(text);
      if (aiItems != null && !aiItems.isEmpty()) {
        return aiItems;
      }
    }
    return parseBatchByRule(text);
  }

  /** 使用 DeepSeek 从 OCR 原始文本/Markdown 兜底提取结构化周课表 */
  public List<Map<String, Object>> parseTimetableFromOcr(String ocrText) {
    if (!StringUtils.hasText(ocrText)
        || !StringUtils.hasText(properties.getAi().getDeepseek().getApiKey())) {
      return List.of();
    }
    try {
      SmartScheduleProperties.Deepseek deepseek = properties.getAi().getDeepseek();
      String truncated =
          ocrText.length() > 12000 ? ocrText.substring(0, 12000) : ocrText;
      Map<String, Object> payload = new LinkedHashMap<>();
      payload.put("model", deepseek.getModel());
      payload.put("temperature", 0.1);
      payload.put("response_format", Map.of("type", "json_object"));
      payload.put(
          "messages",
          List.of(
              Map.of("role", "system", "content", TIMETABLE_OCR_PROMPT),
              Map.of("role", "user", "content", truncated)));

      HttpHeaders headers = new HttpHeaders();
      headers.setContentType(MediaType.APPLICATION_JSON);
      headers.setBearerAuth(deepseek.getApiKey());
      HttpEntity<String> entity =
          new HttpEntity<>(objectMapper.writeValueAsString(payload), headers);

      String url = deepseek.getBaseUrl() + "/chat/completions";
      String response = restTemplate.postForObject(url, entity, String.class);
      if (!StringUtils.hasText(response)) {
        return List.of();
      }
      JsonNode root = objectMapper.readTree(response);
      String content = root.path("choices").path(0).path("message").path("content").asText("");
      if (!StringUtils.hasText(content)) {
        return List.of();
      }
      JsonNode parsedRoot = objectMapper.readTree(content);
      JsonNode arr = parsedRoot.isArray() ? parsedRoot : parsedRoot.path("courses");
      if (!arr.isArray() || arr.isEmpty()) {
        return List.of();
      }
      List<Map<String, Object>> courses = new ArrayList<>();
      for (JsonNode n : arr) {
        String name = n.path("courseName").asText("").trim();
        if (!StringUtils.hasText(name)) continue;
        int dow = n.path("dayOfWeek").asInt(0);
        if (dow < 1 || dow > 7) continue;
        int sp = Math.max(1, Math.min(12, n.path("startPeriod").asInt(1)));
        int ep = Math.max(sp, Math.min(12, n.path("endPeriod").asInt(Math.min(12, sp + 1))));
        int sw = Math.max(1, Math.min(25, n.path("startWeek").asInt(1)));
        int ew = Math.max(sw, Math.min(25, n.path("endWeek").asInt(16)));
        int parity = n.path("weekParity").asInt(0);
        if (parity < 0 || parity > 2) parity = 0;

        Map<String, Object> c = new LinkedHashMap<>();
        c.put("courseName", name.length() > 60 ? name.substring(0, 60) : name);
        String teacher = n.path("teacher").asText("").trim();
        String location = n.path("location").asText("").trim();
        c.put("teacher", teacher.length() > 32 ? teacher.substring(0, 32) : teacher);
        c.put("location", location.length() > 60 ? location.substring(0, 60) : location);
        c.put("dayOfWeek", dow);
        c.put("startPeriod", sp);
        c.put("endPeriod", ep);
        c.put("startWeek", sw);
        c.put("endWeek", ew);
        c.put("weekParity", parity);
        c.put("color", TimetableDocumentParser.pickColor(name));
        c.put("source", "ppocr-ai");
        c.put("conflict", false);
        courses.add(c);
      }
      return courses;
    } catch (Exception e) {
      log.warn("DeepSeek OCR 课表兜底解析失败: {}", e.getMessage());
      return List.of();
    }
  }

  /** 语音文件转文字（兼容 OpenAI Audio Transcriptions 接口，支持本地免密 Whisper/SenseVoice 服务） */
  public String transcribeAudio(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BusinessException("音频文件不能为空");
    }
    SmartScheduleProperties.Asr asr = properties.getAi().getAsr();
    if (asr == null || !StringUtils.hasText(asr.getApiUrl())) {
      throw new BusinessException("服务端暂未配置语音转写服务地址，请使用系统语音识别");
    }
    boolean isLocalUrl =
        asr.getApiUrl().contains("://localhost") || asr.getApiUrl().contains("://127.0.0.1");
    boolean hasKey = StringUtils.hasText(asr.getApiKey());
    if (!hasKey && !asr.isAllowNoKey() && !isLocalUrl) {
      throw new BusinessException("服务端暂未配置云端语音转写密钥，请使用系统语音识别");
    }
    try {
      String filename =
          StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : "voice.wav";
      ByteArrayResource resource =
          new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
              return filename;
            }
          };
      MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
      body.add("file", resource);
      body.add("model", StringUtils.hasText(asr.getModel()) ? asr.getModel() : "FunAudioLLM/SenseVoiceSmall");

      HttpHeaders headers = new HttpHeaders();
      headers.setContentType(MediaType.MULTIPART_FORM_DATA);
      if (hasKey) {
        headers.setBearerAuth(asr.getApiKey());
      }
      HttpEntity<MultiValueMap<String, Object>> entity = new HttpEntity<>(body, headers);

      String response = restTemplate.postForObject(asr.getApiUrl(), entity, String.class);
      if (!StringUtils.hasText(response)) {
        throw new BusinessException("语音转写返回为空，请重试");
      }
      JsonNode root = objectMapper.readTree(response);
      String text = root.path("text").asText("").trim();
      if (!StringUtils.hasText(text)) {
        throw new BusinessException("未识别到清晰语音，请靠近麦克风重试");
      }
      return text;
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      log.warn("云端语音转写失败: {}", e.getMessage());
      throw new BusinessException("云端语音转写失败：" + e.getMessage());
    }
  }

  private List<ParsedTodo> parseBatchByDeepSeek(String text) {
    try {
      SmartScheduleProperties.Deepseek deepseek = properties.getAi().getDeepseek();
      LocalDate today = LocalDate.now();
      String weekday = weekdayCn(today.getDayOfWeek());
      String dateContext = "今天是 " + today + "（" + weekday + "）。";

      Map<String, Object> payload = new LinkedHashMap<>();
      payload.put("model", deepseek.getModel());
      payload.put("temperature", 0.1);
      payload.put("response_format", Map.of("type", "json_object"));
      payload.put(
          "messages",
          List.of(
              Map.of("role", "system", "content", BATCH_SYSTEM_PROMPT + "\n" + dateContext),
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
      JsonNode parsedRoot = objectMapper.readTree(content);
      JsonNode itemsNode = parsedRoot.isArray() ? parsedRoot : parsedRoot.path("items");
      if (!itemsNode.isArray() || itemsNode.isEmpty()) {
        return null;
      }
      List<ParsedTodo> results = new ArrayList<>();
      for (JsonNode node : itemsNode) {
        ParsedTodo item = mapJsonNodeToParsedTodo(node);
        if (StringUtils.hasText(item.getTitle())) {
          results.add(item);
        }
      }
      return results;
    } catch (Exception e) {
      log.warn("DeepSeek 批量解析失败，回退本地规则: {}", e.getMessage());
      return null;
    }
  }

  private List<ParsedTodo> parseBatchByRule(String text) {
    List<String> clauses = splitMultiScheduleClauses(text);
    List<ParsedTodo> results = new ArrayList<>();
    LocalDate inheritedDate = null;
    for (String clause : clauses) {
      if (!StringUtils.hasText(clause)) {
        continue;
      }
      boolean hasExplicitDate = EXPLICIT_DATE_CUE.matcher(clause).find();
      ParsedTodo item = parseByRule(clause, hasExplicitDate ? null : inheritedDate);
      if (item.getStartTime() != null) {
        inheritedDate = item.getStartTime().toLocalDate();
      } else if (item.getDeadline() != null) {
        inheritedDate = item.getDeadline().toLocalDate();
      }
      results.add(item);
    }
    if (results.isEmpty()) {
      results.add(parseByRule(text, null));
    }
    return results;
  }

  List<String> splitMultiScheduleClauses(String rawText) {
    if (!StringUtils.hasText(rawText)) {
      return List.of();
    }
    String normalized = rawText.replace('\r', '\n').trim();
    String[] firstPass = CLAUSE_CONNECTOR_SPLIT.split(normalized);
    List<String> clauses = new ArrayList<>();
    for (String segment : firstPass) {
      String seg = segment.trim();
      if (!StringUtils.hasText(seg)) {
        continue;
      }
      // 二次拆分逗号：仅当逗号后紧跟新的日期或时间线索时才拆条
      String[] commaParts = seg.split("[，,]");
      StringBuilder current = new StringBuilder();
      for (String partRaw : commaParts) {
        String part = partRaw.trim();
        if (!StringUtils.hasText(part)) {
          continue;
        }
        if (current.length() > 0 && DATE_TIME_START_CUE.matcher(part).find()) {
          String prev = current.toString().trim();
          if (prev.length() >= 2) {
            clauses.add(prev);
            current.setLength(0);
          }
        }
        if (current.length() > 0) {
          current.append("，");
        }
        current.append(part);
      }
      if (current.length() > 0) {
        clauses.add(current.toString().trim());
      }
    }
    return clauses;
  }

  private String weekdayCn(DayOfWeek dayOfWeek) {
    return switch (dayOfWeek) {
      case MONDAY -> "星期一";
      case TUESDAY -> "星期二";
      case WEDNESDAY -> "星期三";
      case THURSDAY -> "星期四";
      case FRIDAY -> "星期五";
      case SATURDAY -> "星期六";
      case SUNDAY -> "星期日";
    };
  }

  private ParsedTodo mapJsonNodeToParsedTodo(JsonNode node) {
    ParsedTodo parsed = new ParsedTodo();
    parsed.setTitle(node.path("title").asText(""));
    parsed.setDescription(node.path("description").asText(""));
    parsed.setLocation(node.path("location").asText(""));
    parsed.setStartTime(parseDateTime(node.path("startTime").asText("")));
    parsed.setEndTime(parseDateTime(node.path("endTime").asText("")));
    parsed.setDeadline(parseDateTime(node.path("deadline").asText("")));
    parsed.setTag(normalizeTag(node.path("tag").asText("")));
    parsed.setEventType(normalizeEventType(node.path("eventType").asText("其他")));
    if (parsed.getStartTime() != null
        && parsed.getEndTime() != null
        && !parsed.getEndTime().isAfter(parsed.getStartTime())) {
      parsed.setEndTime(null);
    }
    if (parsed.getStartTime() != null
        && parsed.getDeadline() != null
        && parsed.getDeadline().isBefore(parsed.getStartTime())) {
      parsed.setDeadline(null);
    }
    boolean high = "high".equalsIgnoreCase(node.path("confidence").asText("low"));
    parsed.setConfidence(high ? 1 : 2);
    parsed.setScore(high ? 0.9 : 0.45);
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
      return mapJsonNodeToParsedTodo(node);
    } catch (Exception e) {
      log.warn("DeepSeek 解析失败，回退本地规则: {}", e.getMessage());
      return null;
    }
  }

  /** 本地规则兜底解析（支持日期继承与时间段起止识别） */
  private ParsedTodo parseByRule(String text, LocalDate inheritedDate) {
    ParsedTodo parsed = new ParsedTodo();
    String location = detectLocation(text);
    parsed.setTitle(buildTitle(text, location));
    parsed.setDescription(text);
    parsed.setLocation(location);
    parsed.setTag(detectTag(text));
    parsed.setEventType(detectEventType(text));

    // 截止时间单独识别；识别到截止语句后，开始时间只在剩余语句中查找
    DeadlineResult deadlineResult = detectDeadline(text);
    LocalDateTime deadline = deadlineResult.time;
    String restText =
        deadlineResult.span == null
            ? text
            : text.substring(0, deadlineResult.span[0])
                + "，"
                + text.substring(deadlineResult.span[1]);
    LocalDateTime[] range = detectTimeRange(restText, inheritedDate);
    LocalDateTime start = range != null ? range[0] : detectTime(restText, inheritedDate);
    LocalDateTime end = range != null ? range[1] : null;
    if (start != null && end != null && !end.isAfter(start)) {
      end = null;
    }
    if (start != null && deadline != null && deadline.isBefore(start)) {
      // 截止早于开始属于报名截止等补充时间，不作为待办截止时间
      deadline = null;
    }
    parsed.setStartTime(start);
    parsed.setEndTime(end);
    parsed.setDeadline(deadline);

    boolean confident = (start != null || deadline != null) && StringUtils.hasText(location);
    parsed.setConfidence(confident ? 1 : 2);
    parsed.setScore(confident ? 0.85 : 0.4);
    return parsed;
  }

  private String buildTitle(String text, String location) {
    String trimmed = text.trim().replaceAll("\\s+", " ");
    // 去掉开头的【公告栏】/发送方抬头
    trimmed = trimmed.replaceFirst("^(【[^】]*】|\\[[^\\]]*\\])\\s*", "");
    // 去掉「课程安排：」「通知：」这类短前缀（仅中文/字母，避免误切 14:30 这类时间）
    trimmed = trimmed.replaceFirst("^[\\u4e00-\\u9fa5A-Za-z]{1,8}[：:]\\s*", "");
    // 去掉开头的时间/日期/地点描述，标题更干净（原始文本仍完整保留在描述中）
    for (int i = 0; i < 4; i++) {
      String before = trimmed;
      trimmed =
          trimmed.replaceFirst(
              "^(今天|明天|后天|大后天|今晚|明晚|今早|明早|本周|下周|这周|周[一二三四五六日天]|星期[一二三四五六日天])\\s*", "");
      trimmed =
          trimmed.replaceFirst(
              "^(凌晨|早上|上午|中午|下午|傍晚|晚上)?\\s*(\\d{1,2}|[零一二三四五六七八九十两]{1,3})\\s*[:：点时]\\s*(\\d{1,2}|半|[零一二三四五六七八九十]{1,3})?\\s*分?(?:\\s*(?:到|至|-|—|~|～)\\s*(?:凌晨|早上|上午|中午|下午|傍晚|晚上)?\\s*(?:\\d{1,2}|[零一二三四五六七八九十两]{1,3})\\s*[:：点时]\\s*(?:\\d{1,2}|半|[零一二三四五六七八九十]{1,3})?\\s*分?)?\\s*",
              "");
      if (StringUtils.hasText(location)) {
        trimmed =
            trimmed.replaceFirst(
                "^(在|于|地点[:：]?)?\\s*"
                    + Pattern.quote(location)
                    + "\\s*(召开|举行|举办|开(?!会)|有)?\\s*",
                "");
      }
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
    return detectTime(text, null);
  }

  private LocalDateTime[] detectTimeRange(String text, LocalDate inheritedDate) {
    if (!StringUtils.hasText(text)) {
      return null;
    }
    Matcher m = TIME_RANGE_PATTERN.matcher(text);
    if (!m.find()) {
      return null;
    }
    String startPeriod = m.group(1);
    Integer startHour = parseFlexibleHour(m.group(2));
    int startMin = parseFlexibleMinute(m.group(4));
    String endPeriod = m.group(5);
    Integer endHour = parseFlexibleHour(m.group(6));
    int endMin = parseFlexibleMinute(m.group(8));
    if (startHour == null || endHour == null) {
      return null;
    }
    String contextPeriod = startPeriod != null ? startPeriod : findPeriodInText(text);
    startHour = applyPeriod(startHour, contextPeriod);
    if (endPeriod != null) {
      endHour = applyPeriod(endHour, endPeriod);
    } else if (containsAny(contextPeriod, "下午", "晚上", "傍晚", "今晚", "明晚", "夜间")
        && endHour < 12) {
      endHour += 12;
    } else if (endHour < startHour && endHour + 12 <= 23) {
      endHour += 12;
    }
    startHour = Math.min(Math.max(startHour, 0), 23);
    endHour = Math.min(Math.max(endHour, 0), 23);
    startMin = Math.min(Math.max(startMin, 0), 59);
    endMin = Math.min(Math.max(endMin, 0), 59);

    LocalDate date = detectDateOnly(text);
    LocalDate finalDate = date != null ? date : (inheritedDate != null ? inheritedDate : LocalDate.now());
    LocalDateTime start = LocalDateTime.of(finalDate, LocalTime.of(startHour, startMin));
    LocalDateTime end = LocalDateTime.of(finalDate, LocalTime.of(endHour, endMin));
    if (!end.isAfter(start)) {
      end = end.plusHours(1);
    }
    return new LocalDateTime[] {start, end};
  }

  private Integer parseFlexibleHour(String token) {
    if (!StringUtils.hasText(token)) {
      return null;
    }
    Integer num = parseIntOrNull(token);
    if (num != null) {
      return num;
    }
    int cn = cnToInt(token);
    return cn >= 0 ? cn : null;
  }

  private int parseFlexibleMinute(String token) {
    if (!StringUtils.hasText(token)) {
      return 0;
    }
    if ("半".equals(token)) {
      return 30;
    }
    Integer num = parseIntOrNull(token);
    if (num != null) {
      return num;
    }
    int cn = cnToInt(token);
    return cn >= 0 ? cn : 0;
  }

  private String findPeriodInText(String text) {
    for (String p : new String[] {"下午", "晚上", "傍晚", "今晚", "明晚", "夜间", "中午", "正午", "上午", "早上"}) {
      if (text.contains(p)) {
        return p;
      }
    }
    return null;
  }

  private int applyPeriod(int hour, String period) {
    if (period == null) {
      return Math.min(hour, 23);
    }
    boolean afternoon = containsAny(period, "下午", "晚上", "傍晚", "今晚", "明晚", "夜间");
    boolean noon = period.contains("中午") || period.contains("正午");
    if ((afternoon || noon) && hour < 12) {
      hour += 12;
    }
    return Math.min(hour, 23);
  }

  private LocalDate detectDateOnly(String text) {
    LocalDate today = LocalDate.now();
    LocalDate date = null;
    if (text.contains("大后天")) {
      date = today.plusDays(3);
    } else if (text.contains("后天")) {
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
    return date;
  }

  private LocalDateTime detectTime(String text, LocalDate inheritedDate) {
    LocalDate today = LocalDate.now();
    LocalDate date = detectDateOnly(text);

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
    LocalDate finalDate = date != null ? date : (inheritedDate != null ? inheritedDate : today);
    int finalHour = hour == null ? 9 : hour;
    int finalMinute = Math.min(Math.max(minute, 0), 59);
    return LocalDateTime.of(finalDate, LocalTime.of(finalHour, finalMinute));
  }

  private record DeadlineResult(LocalDateTime time, int[] span) {}

  /** 识别「截止时间」语句：返回解析出的时间以及该语句在原文中的位置 */
  private DeadlineResult detectDeadline(String text) {
    if (!StringUtils.hasText(text)) {
      return new DeadlineResult(null, null);
    }
    int bestIndex = Integer.MAX_VALUE;
    String cue = null;
    boolean beforeStyle = false;
    for (String candidate : DEADLINE_AFTER_CUES) {
      int idx = text.toLowerCase().indexOf(candidate.toLowerCase());
      if (idx >= 0 && idx < bestIndex) {
        bestIndex = idx;
        cue = candidate;
        beforeStyle = false;
      }
    }
    for (String candidate : DEADLINE_BEFORE_CUES) {
      int idx = text.indexOf(candidate);
      if (idx >= 0 && idx < bestIndex) {
        bestIndex = idx;
        cue = candidate;
        beforeStyle = true;
      }
    }
    if (cue == null) {
      return new DeadlineResult(null, null);
    }
    int clauseStart = 0;
    for (int i = bestIndex - 1; i >= 0; i--) {
      if (isClauseDelimiter(text.charAt(i))) {
        clauseStart = i + 1;
        break;
      }
    }
    int clauseEnd = text.length();
    for (int i = bestIndex; i < text.length(); i++) {
      if (isClauseDelimiter(text.charAt(i))) {
        clauseEnd = i;
        break;
      }
    }
    int phraseStart = beforeStyle ? clauseStart : bestIndex + cue.length();
    int phraseEnd = beforeStyle ? bestIndex : clauseEnd;
    String phrase = text.substring(phraseStart, phraseEnd);
    LocalDateTime time = detectTime(phrase);
    if (time == null) {
      return new DeadlineResult(null, null);
    }
    // 整句视为截止时间语句，识别开始时间时将其剔除，避免把截止时间当成开始时间
    return new DeadlineResult(time, new int[] {clauseStart, clauseEnd});
  }

  private boolean isClauseDelimiter(char c) {
    return c == '，'
        || c == ','
        || c == '。'
        || c == '；'
        || c == ';'
        || c == '！'
        || c == '!'
        || c == '？'
        || c == '?'
        || c == '\n';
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
        text, "作业", "考试", "课程", "课表", "排课", "调课", "上课", "学习", "复习", "讲座", "论文", "图书馆", "自习", "大创", "实验", "社团", "选课",
        "教务", "教学安排")) {
      return "学习";
    }
    if (containsAny(text, "航班", "机场", "火车", "高铁", "酒店", "出差", "取票", "车站", "地铁", "打车")) {
      return "出行";
    }
    return "生活";
  }

  private String detectEventType(String text) {
    if (containsAny(text, "课程安排", "课程", "上课", "讲座", "课表", "排课", "调课", "选课", "考试", "教学")) {
      return "课程安排";
    }
    if (containsAny(text, "会议", "开会")) {
      return "会议";
    }
    if (containsAny(text, "快递", "取件")) {
      return "快递";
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

  private String normalizeEventType(String type) {
    if (!StringUtils.hasText(type)) {
      return "其他";
    }
    if (containsAny(type, "课程", "上课", "讲座", "课表", "教学", "考试", "作业")) {
      return "课程安排";
    }
    if (containsAny(type, "会议", "开会")) {
      return "会议";
    }
    if (containsAny(type, "快递", "取件")) {
      return "快递";
    }
    if (containsAny(type, "预约", "挂号")) {
      return "预约";
    }
    if (containsAny(type, "缴费", "付款")) {
      return "缴费";
    }
    if (containsAny(type, "面试")) {
      return "面试";
    }
    if (containsAny(type, "订票", "车票", "机票")) {
      return "订票";
    }
    return type.trim();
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
