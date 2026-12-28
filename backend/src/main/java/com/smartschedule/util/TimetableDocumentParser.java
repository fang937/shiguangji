package com.smartschedule.util;

import com.smartschedule.service.PpOcrClient.OcrDocumentResult;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/**
 * 零依赖 HTML 表格 2D 矩阵与混合文档课表解析引擎：
 * 适配 PP-StructureV3 返回的教务课表 HTML <table>（含 rowspan/colspan 合并单元格）及 PDF 文本列表，
 * 输出结构化周课表 CourseItem（含节次/周次/单双周/教师/教室/配色）与冲突检测报告。
 */
public final class TimetableDocumentParser {

  private static final Pattern TR_PATTERN =
      Pattern.compile("<tr\\b[^>]*>(.*?)</tr>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  private static final Pattern CELL_PATTERN =
      Pattern.compile("<t([dh])\\b([^>]*)>(.*?)</t\\1>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  private static final Pattern ROWSPAN_PATTERN =
      Pattern.compile("rowspan\\s*=\\s*[\"']?(\\d+)", Pattern.CASE_INSENSITIVE);
  private static final Pattern COLSPAN_PATTERN =
      Pattern.compile("colspan\\s*=\\s*[\"']?(\\d+)", Pattern.CASE_INSENSITIVE);
  private static final Pattern BR_TAG =
      Pattern.compile("<(?:br\\s*/?|/p|/div|/li)>", Pattern.CASE_INSENSITIVE);
  private static final Pattern ANY_TAG = Pattern.compile("<[^>]+>");

  private static final Pattern PERIOD_RANGE =
      Pattern.compile("第?\\s*(\\d{1,2})\\s*[-~至到,，、]\\s*(\\d{1,2})\\s*节?");
  private static final Pattern PERIOD_SINGLE = Pattern.compile("第?\\s*(\\d{1,2})\\s*节");
  private static final Pattern CLOCK_RANGE =
      Pattern.compile("(\\d{1,2})[:：](\\d{2})\\s*[-~至到]\\s*(\\d{1,2})[:：](\\d{2})");
  private static final Pattern WEEK_RANGE =
      Pattern.compile(
          "第?\\s*(\\d{1,2})\\s*[-~至到]\\s*(\\d{1,2})\\s*周?(?:\\s*[\\(（]?([单双])周?[\\)）]?)?");
  private static final Pattern WEEK_LIST =
      Pattern.compile("(\\d{1,2}(?:\\s*[,，、]\\s*\\d{1,2})+)\\s*周");
  private static final Pattern LOCATION_LABELED =
      Pattern.compile("(?:地点|教室|场地|考场|上课地点|位置)[:：]?\\s*([^\\s,，;；/\\n]+)");
  private static final Pattern LOCATION_AT = Pattern.compile("@\\s*([^\\s,，;；/\\n]+)");
  private static final Pattern LOCATION_ROOM =
      Pattern.compile(
          "([\\u4e00-\\u9fa5A-Za-z]{1,8}(?:楼|馆|室|教|中心|操场|机房)[A-Za-z0-9\\-一二三四五六七八九十]*\\d{1,4}|教[一二三四五六七八九十\\d]+[-\\s]?\\d{2,4}|\\b[A-Za-z]{1,3}\\d?[-\\s]?\\d{3,4}\\b|\\bRoom\\s+[A-Za-z0-9\\-]+\\b)",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern TEACHER_LABELED =
      Pattern.compile("(?:教师|老师|授课)[:：]\\s*([\\u4e00-\\u9fa5A-Za-z·]{2,12})");
  private static final Pattern TEACHER_TITLE =
      Pattern.compile("([\\u4e00-\\u9fa5]{1,3}(?:教授|副教授|讲师|老师))");

  private static final String[] WEEKDAY_NAMES = {"", "周一", "周二", "周三", "周四", "周五", "周六", "周日"};

  /** 与极简石墨黑金视觉体系协调的高对比度低饱和度课表配色板 */
  public static final String[] COURSE_COLORS = {
    "#2D3748", // 暮灰蓝
    "#92400E", // 琥珀深棕
    "#1E4D40", // 墨玉青
    "#4C3A5E", // 绛紫灰
    "#7C2D12", // 铁锈暖橙
    "#334155", // 石板灰
    "#57534E", // 暖炭褐
    "#3F4E4F"  // 松烟墨
  };

  private TimetableDocumentParser() {}

  public static String pickColor(String courseName) {
    if (!StringUtils.hasText(courseName)) return COURSE_COLORS[0];
    int idx = Math.floorMod(courseName.trim().hashCode(), COURSE_COLORS.length);
    return COURSE_COLORS[idx];
  }

  /** 综合解析 PP-OCR 输出：优先解析 HTML 表格生成结构化周课程，再用纯文本补全作业/考试/列表型课表 */
  public static Map<String, Object> parse(
      OcrDocumentResult ocr, LocalDate today, LocalDate semesterStartDate, int weeksAhead) {
    LocalDate baseToday = today == null ? LocalDate.now() : today;
    int weeks = Math.max(1, Math.min(weeksAhead, 8));
    List<Map<String, Object>> courses = new ArrayList<>();
    Set<String> courseDedup = new HashSet<>();

    if (ocr.htmlTables() != null) {
      for (String tableHtml : ocr.htmlTables()) {
        for (Map<String, Object> c : parseHtmlTable(tableHtml)) {
          String key = dedupKey(c);
          if (courseDedup.add(key)) {
            courses.add(c);
          }
        }
      }
    }

    // 若未提取出 HTML 表格，尝试把 Markdown 管道表转换为 HTML 表格解析
    if (courses.isEmpty() && StringUtils.hasText(ocr.fullMarkdown())) {
      for (String mdTableHtml : extractMarkdownTablesAsHtml(ocr.fullMarkdown())) {
        for (Map<String, Object> c : parseHtmlTable(mdTableHtml)) {
          String key = dedupKey(c);
          if (courseDedup.add(key)) {
            courses.add(c);
          }
        }
      }
    }

    // 解析非表格纯文本（如果表格未提取出课程，则同时回退解析全部文本中的列表型课表）
    List<Map<String, Object>> extraItems = new ArrayList<>();
    final boolean hasTableCourses = !courses.isEmpty();
    String fallbackText =
        !hasTableCourses
            ? (StringUtils.hasText(ocr.plainText()) ? ocr.plainText() : stripHtml(ocr.fullMarkdown()))
            : ocr.plainText();
    if (StringUtils.hasText(fallbackText)) {
      List<Map<String, Object>> parsedList =
          CampusScheduleParser.parse(fallbackText, baseToday, semesterStartDate, weeks);
      for (Map<String, Object> item : parsedList) {
        String kind = String.valueOf(item.getOrDefault("kind", "course"));
        if ("course".equals(kind) && !hasTableCourses) {
          Map<String, Object> conv = scheduleItemToCourse(item);
          if (conv != null && courseDedup.add(dedupKey(conv))) {
            courses.add(conv);
          }
        } else if (!"course".equals(kind)) {
          extraItems.add(item);
        }
      }
    }

    List<String> conflicts = detectConflicts(courses);

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("ocrEngine", ocr.engine());
    out.put("rawMarkdown", ocr.fullMarkdown());
    out.put("courses", courses);
    out.put("items", extraItems);
    out.put("conflicts", conflicts);
    out.put("courseCount", courses.size());
    out.put("itemCount", extraItems.size());
    return out;
  }

  /** 解析单个 HTML <table> 为 2D 网格并提取结构化周课程 */
  public static List<Map<String, Object>> parseHtmlTable(String tableHtml) {
    if (!StringUtils.hasText(tableHtml)) return List.of();
    List<List<RawCell>> rawRows = new ArrayList<>();
    Matcher trMatcher = TR_PATTERN.matcher(tableHtml);
    while (trMatcher.find()) {
      String rowHtml = trMatcher.group(1);
      List<RawCell> rowCells = new ArrayList<>();
      Matcher cMatcher = CELL_PATTERN.matcher(rowHtml);
      while (cMatcher.find()) {
        String attrs = cMatcher.group(2);
        String body = cMatcher.group(3);
        int rs = clampSpan(extractAttrInt(attrs, ROWSPAN_PATTERN));
        int cs = clampSpan(extractAttrInt(attrs, COLSPAN_PATTERN));
        rowCells.add(new RawCell(cleanCellHtml(body), rs, cs));
      }
      if (!rowCells.isEmpty()) {
        rawRows.add(rowCells);
      }
    }
    if (rawRows.size() < 2) return List.of();

    // 展开为矩形 2D 网格，正确处理 rowspan/colspan 合并单元格
    Map<Integer, Map<Integer, GridCell>> grid = new HashMap<>();
    int maxRow = 0;
    int maxCol = 0;
    for (int r = 0; r < rawRows.size(); r++) {
      Map<Integer, GridCell> rowMap = grid.computeIfAbsent(r, k -> new HashMap<>());
      int colCursor = 0;
      for (RawCell raw : rawRows.get(r)) {
        while (rowMap.containsKey(colCursor)) {
          colCursor++;
        }
        GridCell origin = new GridCell(raw.text, r, raw.rowSpan, raw.colSpan, true);
        for (int dr = 0; dr < raw.rowSpan; dr++) {
          Map<Integer, GridCell> targetRow = grid.computeIfAbsent(r + dr, k -> new HashMap<>());
          for (int dc = 0; dc < raw.colSpan; dc++) {
            if (!targetRow.containsKey(colCursor + dc)) {
              targetRow.put(
                  colCursor + dc,
                  dr == 0 && dc == 0
                      ? origin
                      : new GridCell(raw.text, r, raw.rowSpan, raw.colSpan, false));
            }
          }
          maxRow = Math.max(maxRow, r + dr + 1);
        }
        colCursor += raw.colSpan;
        maxCol = Math.max(maxCol, colCursor);
      }
    }

    // 查找表头行（扫描前 10 行，兼容含标题/学号/学期说明的多行表头）
    int headerRowIdx = -1;
    Map<Integer, Integer> colToDay = new LinkedHashMap<>();
    int scanRows = Math.min(maxRow, 10);
    for (int r = 0; r < scanRows; r++) {
      Map<Integer, Integer> candidate = new LinkedHashMap<>();
      Map<Integer, GridCell> rowMap = grid.get(r);
      if (rowMap == null) continue;
      for (int c = 0; c < maxCol; c++) {
        GridCell cell = rowMap.get(c);
        if (cell == null) continue;
        int dow = detectWeekdayHeader(cell.text);
        if (dow > 0) {
          candidate.put(c, dow);
        }
      }
      if (candidate.size() >= 3) {
        headerRowIdx = r;
        colToDay = candidate;
        break;
      }
    }
    // 兜底：部分课表表头仅写单字「一 / 二 / 三 / 四 / 五 / 六 / 日」
    if (headerRowIdx < 0) {
      for (int r = 0; r < scanRows; r++) {
        Map<Integer, Integer> candidate = new LinkedHashMap<>();
        Map<Integer, GridCell> rowMap = grid.get(r);
        if (rowMap == null) continue;
        for (int c = 0; c < maxCol; c++) {
          GridCell cell = rowMap.get(c);
          if (cell == null) continue;
          int dow = detectSingleCharWeekday(cell.text);
          if (dow > 0) {
            candidate.put(c, dow);
          }
        }
        if (candidate.size() >= 5) {
          headerRowIdx = r;
          colToDay = candidate;
          break;
        }
      }
    }
    if (headerRowIdx < 0 || colToDay.isEmpty()) {
      return List.of();
    }

    int firstDayCol = colToDay.keySet().stream().mapToInt(Integer::intValue).min().orElse(1);
    int dataRowCount = maxRow - headerRowIdx - 1;
    boolean singlePeriodRows = dataRowCount >= 9;

    // 推断每一行的默认节次（如果左侧列识别失败，按顺序兜底）
    List<Map<String, Object>> result = new ArrayList<>();
    int fallbackPeriod = 1;
    for (int r = headerRowIdx + 1; r < maxRow; r++) {
      Map<Integer, GridCell> rowMap = grid.get(r);
      if (rowMap == null) continue;
      int[] rowPeriod = detectRowPeriod(rowMap, firstDayCol);
      if (rowPeriod == null) {
        int span = singlePeriodRows ? 1 : 2;
        int s = Math.min(12, fallbackPeriod);
        int e = Math.min(12, s + span - 1);
        rowPeriod = new int[] {s, e};
        fallbackPeriod = Math.min(13, e + 1);
      } else {
        fallbackPeriod = Math.min(13, rowPeriod[1] + 1);
      }

      for (Map.Entry<Integer, Integer> entry : colToDay.entrySet()) {
        int col = entry.getKey();
        int dayOfWeek = entry.getValue();
        GridCell cell = rowMap.get(col);
        if (cell == null || !cell.isOrigin || !StringUtils.hasText(cell.text)) continue;

        int sPeriod = rowPeriod[0];
        int ePeriod = rowPeriod[1];
        if (cell.rowSpan > 1 && rowPeriod[0] == rowPeriod[1]) {
          ePeriod = Math.min(12, sPeriod + cell.rowSpan - 1);
        }

        List<Map<String, Object>> parsed =
            parseCellCourses(cell.text, dayOfWeek, sPeriod, ePeriod);
        result.addAll(parsed);
      }
    }
    return result;
  }

  private static List<Map<String, Object>> parseCellCourses(
      String cellText, int dayOfWeek, int defaultStartP, int defaultEndP) {
    List<Map<String, Object>> list = new ArrayList<>();
    String normalized = cellText.replace("\r\n", "\n").replace("\r", "\n").trim();
    if (!StringUtils.hasText(normalized)) return list;

    // 过滤纯节次/休息/午休占位格
    String compact = normalized.replaceAll("\\s+", "");
    if (compact.matches("^(午休|晚休|休息|无|—|-|/|\\d+)$")) {
      return list;
    }

    // 拆分同格多门课（常见分隔：空行、---、◇ 多课程块）
    String[] blocks = splitCourseBlocks(normalized);
    for (String block : blocks) {
      String trimmed = block.trim();
      if (trimmed.length() < 2) continue;

      int startP = defaultStartP;
      int endP = defaultEndP;
      Matcher pm = PERIOD_RANGE.matcher(trimmed);
      if (pm.find()) {
        int ps = safeInt(pm.group(1), startP);
        int pe = safeInt(pm.group(2), endP);
        if (ps >= 1 && ps <= 12 && pe >= ps && pe <= 12) {
          startP = ps;
          endP = pe;
        }
      }

      int startWeek = 1;
      int endWeek = 16;
      int parity = 0; // 0每周 1单 2双
      Matcher wm = WEEK_RANGE.matcher(trimmed);
      if (wm.find()) {
        int ws = safeInt(wm.group(1), 1);
        int we = safeInt(wm.group(2), 16);
        if (ws >= 1 && ws <= 25 && we >= ws && we <= 25) {
          startWeek = ws;
          endWeek = we;
        }
        String pFlag = wm.group(3);
        if ("单".equals(pFlag)) parity = 1;
        else if ("双".equals(pFlag)) parity = 2;
      } else {
        Matcher wlm = WEEK_LIST.matcher(trimmed);
        if (wlm.find()) {
          String[] nums = wlm.group(1).split("[,，、\\s]+");
          int minW = 99;
          int maxW = 0;
          boolean allOdd = true;
          boolean allEven = true;
          for (String n : nums) {
            int wv = safeInt(n, 0);
            if (wv <= 0) continue;
            minW = Math.min(minW, wv);
            maxW = Math.max(maxW, wv);
            if (wv % 2 == 0) allOdd = false;
            else allEven = false;
          }
          if (maxW >= minW && minW <= 25) {
            startWeek = minW;
            endWeek = maxW;
            if (nums.length >= 2 && allOdd) parity = 1;
            else if (nums.length >= 2 && allEven) parity = 2;
          }
        }
      }
      if (parity == 0) {
        if (trimmed.contains("单周") || trimmed.contains("(单)") || trimmed.contains("（单）")) parity = 1;
        else if (trimmed.contains("双周") || trimmed.contains("(双)") || trimmed.contains("（双）")) parity = 2;
      }

      String location = extractLocation(trimmed);
      String teacher = extractTeacher(trimmed, location);
      String courseName = extractCourseName(trimmed, location, teacher);
      if (!StringUtils.hasText(courseName) || courseName.length() < 2) continue;

      Map<String, Object> course = new LinkedHashMap<>();
      course.put("courseName", truncate(courseName, 60));
      course.put("teacher", truncate(teacher, 32));
      course.put("location", truncate(location, 60));
      course.put("dayOfWeek", dayOfWeek);
      course.put("startPeriod", startP);
      course.put("endPeriod", endP);
      course.put("startWeek", startWeek);
      course.put("endWeek", endWeek);
      course.put("weekParity", parity);
      course.put("color", pickColor(courseName));
      course.put("source", "ppocr");
      course.put("conflict", false);
      list.add(course);
    }
    return list;
  }

  private static String[] splitCourseBlocks(String text) {
    if (text.contains("---")) {
      return text.split("-{3,}");
    }
    if (text.contains("\n\n")) {
      return text.split("\\n\\s*\\n+");
    }
    // 识别同一单元格内出现多次“周”范围标记的情况（例如上行 1-8周、下行 9-16周 另一门课）
    String[] lines = text.split("\\n");
    if (lines.length >= 4) {
      List<String> blocks = new ArrayList<>();
      StringBuilder cur = new StringBuilder();
      boolean sawWeek = false;
      for (String raw : lines) {
        String l = raw.trim();
        if (l.isEmpty()) continue;
        boolean hasWeek =
            WEEK_RANGE.matcher(l).find() || WEEK_LIST.matcher(l).find();
        if (sawWeek && !hasWeek && cur.length() > 0 && !isPureMetaLine(l)) {
          blocks.add(cur.toString());
          cur.setLength(0);
          sawWeek = false;
        }
        if (cur.length() > 0) cur.append("\n");
        cur.append(l);
        if (hasWeek) sawWeek = true;
      }
      if (cur.length() > 0) blocks.add(cur.toString());
      if (blocks.size() > 1) {
        return blocks.toArray(new String[0]);
      }
    }
    return new String[] {text};
  }

  private static boolean isPureMetaLine(String line) {
    return LOCATION_ROOM.matcher(line).matches()
        || LOCATION_LABELED.matcher(line).find()
        || TEACHER_LABELED.matcher(line).find()
        || TEACHER_TITLE.matcher(line).matches()
        || line.matches("^\\(?[\\u4e00-\\u9fa5]{2,4}\\)?$");
  }

  private static String extractLocation(String text) {
    Matcher ml = LOCATION_LABELED.matcher(text);
    if (ml.find()) return ml.group(1).trim();
    Matcher ma = LOCATION_AT.matcher(text);
    if (ma.find()) return ma.group(1).trim();
    Matcher mr = LOCATION_ROOM.matcher(text);
    if (mr.find()) return mr.group(1).trim();
    return "";
  }

  private static String extractTeacher(String text, String location) {
    Matcher tl = TEACHER_LABELED.matcher(text);
    if (tl.find()) return tl.group(1).trim();
    Matcher tt = TEACHER_TITLE.matcher(text);
    if (tt.find()) return tt.group(1).trim();
    // 尝试匹配单独一行的 2-4 字中文姓名
    String[] lines = text.split("\\n");
    for (int i = 1; i < lines.length; i++) {
      String l = lines[i].replaceAll("[◇/|·()（）\\[\\]]", " ").trim();
      if (StringUtils.hasText(location)) l = l.replace(location, " ").trim();
      if (l.matches("^[\\u4e00-\\u9fa5]{2,4}$")
          && !l.contains("周")
          && !l.contains("节")
          && !l.contains("必修")
          && !l.contains("选修")) {
        return l;
      }
    }
    return "";
  }

  private static String extractCourseName(String text, String location, String teacher) {
    String first = text.split("\\n")[0].trim();
    String s = first;
    s = PERIOD_RANGE.matcher(s).replaceAll(" ");
    s = WEEK_RANGE.matcher(s).replaceAll(" ");
    s = WEEK_LIST.matcher(s).replaceAll(" ");
    s = LOCATION_LABELED.matcher(s).replaceAll(" ");
    s = LOCATION_AT.matcher(s).replaceAll(" ");
    s = TEACHER_LABELED.matcher(s).replaceAll(" ");
    if (StringUtils.hasText(location)) s = s.replace(location, " ");
    if (StringUtils.hasText(teacher)) s = s.replace(teacher, " ");
    s = s.replaceAll("[\\(（][单双]周?[\\)）]", " ");
    s = s.replaceAll("[\\[【][^\\]】]*[周节][^\\]】]*[\\]】]", " ");
    s = s.replaceAll("[◇|｜/]+", " ");
    s = s.replaceAll("[(（]\\s*[)）]", " ");
    s = s.replaceAll("\\s+", " ").trim();
    if (!StringUtils.hasText(s) && text.contains("\n")) {
      return extractCourseName(text.substring(text.indexOf('\n') + 1), location, teacher);
    }
    return s;
  }

  /** 检测课程集合中的时间冲突并原地标记 conflict=true */
  public static List<String> detectConflicts(List<Map<String, Object>> courses) {
    List<String> conflicts = new ArrayList<>();
    for (int i = 0; i < courses.size(); i++) {
      Map<String, Object> a = courses.get(i);
      int d1 = toInt(a.get("dayOfWeek"), 0);
      int s1 = toInt(a.get("startPeriod"), 1);
      int e1 = toInt(a.get("endPeriod"), s1);
      int sw1 = toInt(a.get("startWeek"), 1);
      int ew1 = toInt(a.get("endWeek"), 16);
      int p1 = toInt(a.get("weekParity"), 0);

      for (int j = i + 1; j < courses.size(); j++) {
        Map<String, Object> b = courses.get(j);
        int d2 = toInt(b.get("dayOfWeek"), 0);
        if (d1 != d2 || d1 < 1 || d1 > 7) continue;
        int s2 = toInt(b.get("startPeriod"), 1);
        int e2 = toInt(b.get("endPeriod"), s2);
        if (e1 < s2 || e2 < s1) continue;
        int sw2 = toInt(b.get("startWeek"), 1);
        int ew2 = toInt(b.get("endWeek"), 16);
        if (ew1 < sw2 || ew2 < sw1) continue;
        int p2 = toInt(b.get("weekParity"), 0);
        if (p1 != 0 && p2 != 0 && p1 != p2) continue;

        a.put("conflict", true);
        b.put("conflict", true);
        int oStart = Math.max(s1, s2);
        int oEnd = Math.min(e1, e2);
        int wStart = Math.max(sw1, sw2);
        int wEnd = Math.min(ew1, ew2);
        conflicts.add(
            WEEKDAY_NAMES[d1]
                + " 第"
                + oStart
                + (oEnd > oStart ? "-" + oEnd : "")
                + "节：《"
                + a.get("courseName")
                + "》与《"
                + b.get("courseName")
                + "》在第 "
                + wStart
                + "-"
                + wEnd
                + " 周冲突");
      }
    }
    return conflicts;
  }

  private static Map<String, Object> scheduleItemToCourse(Map<String, Object> item) {
    try {
      LocalDateTime start = LocalDateTime.parse(String.valueOf(item.get("startTime")));
      LocalDateTime end = LocalDateTime.parse(String.valueOf(item.get("endTime")));
      int dow = start.getDayOfWeek().getValue();
      int sp = CampusScheduleParser.nearestPeriodForStart(start.toLocalTime());
      int ep = Math.max(sp, CampusScheduleParser.nearestPeriodForEnd(end.toLocalTime()));
      String name = String.valueOf(item.getOrDefault("title", "课程"));
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("courseName", truncate(name, 60));
      m.put("teacher", "");
      m.put("location", String.valueOf(item.getOrDefault("location", "")));
      m.put("dayOfWeek", dow);
      m.put("startPeriod", sp);
      m.put("endPeriod", ep);
      m.put("startWeek", 1);
      m.put("endWeek", 16);
      m.put("weekParity", 0);
      m.put("color", pickColor(name));
      m.put("source", "ppocr");
      m.put("conflict", false);
      return m;
    } catch (Exception e) {
      return null;
    }
  }

  private static int detectWeekdayHeader(String text) {
    String s = text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    if (s.contains("周一") || s.contains("星期一") || s.contains("礼拜一") || s.contains("周1") || s.contains("星期1") || s.startsWith("mon")) return 1;
    if (s.contains("周二") || s.contains("星期二") || s.contains("礼拜二") || s.contains("周2") || s.contains("星期2") || s.startsWith("tue")) return 2;
    if (s.contains("周三") || s.contains("星期三") || s.contains("礼拜三") || s.contains("周3") || s.contains("星期3") || s.startsWith("wed")) return 3;
    if (s.contains("周四") || s.contains("星期四") || s.contains("礼拜四") || s.contains("周4") || s.contains("星期4") || s.startsWith("thu")) return 4;
    if (s.contains("周五") || s.contains("星期五") || s.contains("礼拜五") || s.contains("周5") || s.contains("星期5") || s.startsWith("fri")) return 5;
    if (s.contains("周六") || s.contains("星期六") || s.contains("礼拜六") || s.contains("周6") || s.contains("星期6") || s.startsWith("sat")) return 6;
    if (s.contains("周日")
        || s.contains("周天")
        || s.contains("星期日")
        || s.contains("星期天")
        || s.contains("礼拜日")
        || s.contains("礼拜天")
        || s.contains("周7")
        || s.contains("星期7")
        || s.startsWith("sun")) return 7;
    return 0;
  }

  private static int detectSingleCharWeekday(String text) {
    String s = text.replaceAll("\\s+", "");
    return switch (s) {
      case "一" -> 1;
      case "二" -> 2;
      case "三" -> 3;
      case "四" -> 4;
      case "五" -> 5;
      case "六" -> 6;
      case "日", "天" -> 7;
      default -> 0;
    };
  }

  private static List<String> extractMarkdownTablesAsHtml(String markdown) {
    List<String> tables = new ArrayList<>();
    String[] lines = markdown.split("\\r?\\n");
    List<String> block = new ArrayList<>();
    for (String raw : lines) {
      String line = raw.trim();
      if (line.startsWith("|") && line.endsWith("|") && line.length() >= 3) {
        block.add(line);
      } else {
        if (block.size() >= 3) {
          tables.add(markdownRowsToHtmlTable(block));
        }
        block.clear();
      }
    }
    if (block.size() >= 3) {
      tables.add(markdownRowsToHtmlTable(block));
    }
    return tables;
  }

  private static String markdownRowsToHtmlTable(List<String> rows) {
    StringBuilder sb = new StringBuilder("<table>");
    for (String row : rows) {
      String inner = row.substring(1, row.length() - 1);
      if (inner.replaceAll("[\\s|:\\-]", "").isEmpty()) {
        continue;
      }
      sb.append("<tr>");
      for (String cell : inner.split("\\|", -1)) {
        sb.append("<td>").append(cell.trim()).append("</td>");
      }
      sb.append("</tr>");
    }
    sb.append("</table>");
    return sb.toString();
  }

  private static int[] detectRowPeriod(Map<Integer, GridCell> rowMap, int firstDayCol) {
    StringBuilder sb = new StringBuilder();
    for (int c = 0; c < firstDayCol; c++) {
      GridCell cell = rowMap.get(c);
      if (cell != null && StringUtils.hasText(cell.text)) {
        sb.append(' ').append(cell.text);
      }
    }
    String label = sb.toString().trim();
    if (label.isEmpty()) return null;

    Matcher mr = PERIOD_RANGE.matcher(label);
    if (mr.find()) {
      int ps = safeInt(mr.group(1), -1);
      int pe = safeInt(mr.group(2), -1);
      if (ps >= 1 && ps <= 12 && pe >= ps && pe <= 12) {
        return new int[] {ps, pe};
      }
    }
    Matcher mc = CLOCK_RANGE.matcher(label);
    if (mc.find()) {
      try {
        LocalTime st = LocalTime.of(Integer.parseInt(mc.group(1)), Integer.parseInt(mc.group(2)));
        LocalTime et = LocalTime.of(Integer.parseInt(mc.group(3)), Integer.parseInt(mc.group(4)));
        int sp = CampusScheduleParser.nearestPeriodForStart(st);
        int ep = Math.max(sp, CampusScheduleParser.nearestPeriodForEnd(et));
        return new int[] {sp, ep};
      } catch (Exception ignored) {
        // ignore
      }
    }
    Matcher ms = PERIOD_SINGLE.matcher(label);
    if (ms.find()) {
      int p = safeInt(ms.group(1), -1);
      if (p >= 1 && p <= 12) return new int[] {p, p};
    }
    String compactLabel = label.replaceAll("\\s+", "");
    if (compactLabel.contains("一二") || compactLabel.contains("一、二")) return new int[] {1, 2};
    if (compactLabel.contains("三四") || compactLabel.contains("三、四")) return new int[] {3, 4};
    if (compactLabel.contains("五六") || compactLabel.contains("五、六")) return new int[] {5, 6};
    if (compactLabel.contains("七八") || compactLabel.contains("七、八")) return new int[] {7, 8};
    if (compactLabel.contains("九十") || compactLabel.contains("九、十")) return new int[] {9, 10};
    if (compactLabel.contains("十一十二") || compactLabel.contains("十一、十二")) return new int[] {11, 12};
    Matcher bare = Pattern.compile("\\b(\\d{1,2})\\b").matcher(label);
    if (bare.find()) {
      int p = safeInt(bare.group(1), -1);
      if (p >= 1 && p <= 12) return new int[] {p, p};
    }
    return null;
  }

  private static String cleanCellHtml(String html) {
    String s = BR_TAG.matcher(html).replaceAll("\n");
    s = ANY_TAG.matcher(s).replaceAll("");
    s =
        s.replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'");
    return s.trim();
  }

  private static String stripHtml(String s) {
    if (s == null) return "";
    return cleanCellHtml(s);
  }

  private static int extractAttrInt(String attrs, Pattern pattern) {
    Matcher m = pattern.matcher(attrs);
    if (m.find()) {
      return safeInt(m.group(1), 1);
    }
    return 1;
  }

  private static int clampSpan(int v) {
    return Math.max(1, Math.min(20, v));
  }

  private static int safeInt(String s, int def) {
    try {
      return Integer.parseInt(s.trim());
    } catch (Exception e) {
      return def;
    }
  }

  private static int toInt(Object v, int def) {
    if (v instanceof Number n) return n.intValue();
    return v == null ? def : safeInt(String.valueOf(v), def);
  }

  private static String dedupKey(Map<String, Object> c) {
    return String.valueOf(c.get("courseName")).trim().toLowerCase(Locale.ROOT)
        + "|"
        + c.get("dayOfWeek")
        + "|"
        + c.get("startPeriod")
        + "|"
        + c.get("endPeriod")
        + "|"
        + c.get("startWeek")
        + "|"
        + c.get("endWeek")
        + "|"
        + c.get("weekParity");
  }

  private static String truncate(String s, int max) {
    if (s == null) return "";
    return s.length() <= max ? s : s.substring(0, max);
  }

  private record RawCell(String text, int rowSpan, int colSpan) {}

  private record GridCell(String text, int startRow, int rowSpan, int colSpan, boolean isOrigin) {}
}
