package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.ai.AiParseService;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Result;
import com.smartschedule.dto.CampusCommitRequest;
import com.smartschedule.dto.CampusParseRequest;
import com.smartschedule.dto.ScheduleCreateRequest;
import com.smartschedule.dto.TodoCreateRequest;
import com.smartschedule.service.PpOcrClient;
import com.smartschedule.service.ScheduleService;
import com.smartschedule.service.TodoService;
import com.smartschedule.util.CampusScheduleParser;
import com.smartschedule.util.TimetableDocumentParser;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 自研校园 / 学习通日程导入接口（纯自研解析引擎，不调用 Muse 或任何第三方课表服务）：
 * 支持解析超星学习通作业 DDL、考试安排、教务周课表文本、WakeUp JSON 与 .ics，
 * 并支持一键批量去重导入为本人行程（Schedule）或待办（Todo）。
 */
@Slf4j
@RestController
@RequestMapping("/api/campus")
public class CampusController {

  private final ScheduleService scheduleService;
  private final TodoService todoService;
  private final PpOcrClient ppOcrClient;
  private final AiParseService aiParseService;

  public CampusController(
      ScheduleService scheduleService,
      TodoService todoService,
      PpOcrClient ppOcrClient,
      AiParseService aiParseService) {
    this.scheduleService = scheduleService;
    this.todoService = todoService;
    this.ppOcrClient = ppOcrClient;
    this.aiParseService = aiParseService;
  }

  /** 上传 PDF 或课表图片，通过 Baidu AI Studio PP-OCR (PP-StructureV3) 解析为结构化周课表与日程 */
  @PostMapping("/ocr-parse")
  public Result<Map<String, Object>> ocrParse(
      @RequestParam("file") MultipartFile file,
      @RequestParam(required = false) String semesterStartDate,
      @RequestParam(defaultValue = "2") Integer weeksAhead,
      @RequestParam(required = false) String originalFilename)
      throws IOException {
    if (file == null || file.isEmpty()) {
      throw new BusinessException("请先选择 PDF 课表文档或课表图片");
    }
    String displayFilename =
        StringUtils.hasText(originalFilename)
            ? originalFilename.trim()
            : file.getOriginalFilename();
    LocalDate semDate = null;
    if (StringUtils.hasText(semesterStartDate)) {
      try {
        semDate = LocalDate.parse(semesterStartDate.trim());
      } catch (Exception ignored) {
        semDate = null;
      }
    }
    PpOcrClient.OcrDocumentResult ocr =
        ppOcrClient.parseDocument(file.getBytes(), displayFilename);
    Map<String, Object> parsed =
        TimetableDocumentParser.parse(ocr, LocalDate.now(), semDate, weeksAhead);
    String rawSource =
        StringUtils.hasText(ocr.fullMarkdown()) ? ocr.fullMarkdown() : ocr.plainText();
    // 优先使用 DeepSeek 清洗并结构化 PP-OCR 教务课表（彻底解决正方/强智多课同格、表头漏列、冗长字段问题），失败时自动沿用本地规则结果
    if (StringUtils.hasText(rawSource)) {
      List<Map<String, Object>> aiCourses = aiParseService.parseTimetableFromOcr(rawSource);
      if (!aiCourses.isEmpty()) {
        List<String> conflicts = TimetableDocumentParser.detectConflicts(aiCourses);
        parsed.put("courses", aiCourses);
        parsed.put("courseCount", aiCourses.size());
        parsed.put("conflicts", conflicts);
      }
    }
    int courseCount = ((Number) parsed.getOrDefault("courseCount", 0)).intValue();
    log.info(
        "PP-OCR 解析完成 file={}, htmlTables={}, courses={}, items={}, rawLen={}",
        displayFilename,
        ocr.htmlTables() == null ? 0 : ocr.htmlTables().size(),
        courseCount,
        parsed.getOrDefault("itemCount", 0),
        rawSource == null ? 0 : rawSource.length());
    parsed.put("fileName", displayFilename);
    return Result.ok(parsed);
  }

  /** 解析学习通作业/考试/教务课表文本，返回预览列表（不直接落库） */
  @PostMapping("/parse")
  public Result<Map<String, Object>> parse(@Valid @RequestBody CampusParseRequest request) {
    int weeks = request.getWeeksAhead() == null ? 2 : request.getWeeksAhead();
    List<Map<String, Object>> items =
        CampusScheduleParser.parse(
            request.getRawText(), LocalDate.now(), request.getSemesterStartDate(), weeks);
    if (items.isEmpty()) {
      throw new BusinessException(
          "未识别到有效的课程、考试或学习通截止时间，请确认包含具体日期时间或「周一 第1-2节」格式");
    }
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("total", items.size());
    data.put("items", items);
    return Result.ok(data);
  }

  /** 将用户勾选确认的校园/学习通日程批量写入行程与/或待办（自动去重） */
  @PostMapping("/import")
  public Result<Map<String, Object>> commit(@Valid @RequestBody CampusCommitRequest request) {
    Long userId = StpUtil.getLoginIdAsLong();
    List<ScheduleCreateRequest> schedList = new ArrayList<>();
    int todoImported = 0;
    int todoSkipped = 0;

    for (CampusCommitRequest.CampusItem item : request.getItems()) {
      String mode = item.getImportAs() == null ? "schedule" : item.getImportAs().trim().toLowerCase();
      if (("schedule".equals(mode) || "both".equals(mode))
          && item.getStartTime() != null
          && item.getEndTime() != null
          && item.getEndTime().isAfter(item.getStartTime())) {
        ScheduleCreateRequest req = new ScheduleCreateRequest();
        req.setTitle(item.getTitle());
        req.setLocation(item.getLocation());
        req.setStartTime(item.getStartTime());
        req.setEndTime(item.getEndTime());
        req.setRemark(item.getRemark());
        req.setHardConstraint(item.getHardConstraint() == null ? 0 : item.getHardConstraint());
        req.setRemindOffsetMinutes(
            item.getRemindOffsetMinutes() == null ? 15 : item.getRemindOffsetMinutes());
        req.setSource(4);
        schedList.add(req);
      }

      if ("todo".equals(mode) || "both".equals(mode)) {
        try {
          TodoCreateRequest todo = new TodoCreateRequest();
          todo.setTitle(item.getTitle());
          todo.setDescription(item.getRemark());
          todo.setLocation(item.getLocation());
          todo.setStartTime(item.getStartTime());
          todo.setDeadline(item.getEndTime());
          todo.setTag("学习");
          todo.setPriority("exam".equals(item.getKind()) ? 3 : 2);
          todo.setConfidence(1);
          todo.setSource(1);
          todoService.create(userId, todo);
          todoImported++;
        } catch (Exception e) {
          todoSkipped++;
        }
      }
    }

    int scheduleImported = 0;
    int scheduleDuplicated = 0;
    if (!schedList.isEmpty()) {
      Map<String, Object> summary = scheduleService.batchImport(userId, schedList);
      scheduleImported = ((Number) summary.getOrDefault("imported", 0)).intValue();
      scheduleDuplicated = ((Number) summary.getOrDefault("duplicated", 0)).intValue();
    }

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("scheduleImported", scheduleImported);
    out.put("scheduleDuplicated", scheduleDuplicated);
    out.put("todoImported", todoImported);
    out.put("todoSkipped", todoSkipped);
    return Result.ok(out);
  }
}
