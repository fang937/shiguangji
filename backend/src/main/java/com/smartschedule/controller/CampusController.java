package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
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
@RestController
@RequestMapping("/api/campus")
public class CampusController {

  private final ScheduleService scheduleService;
  private final TodoService todoService;
  private final PpOcrClient ppOcrClient;

  public CampusController(
      ScheduleService scheduleService, TodoService todoService, PpOcrClient ppOcrClient) {
    this.scheduleService = scheduleService;
    this.todoService = todoService;
    this.ppOcrClient = ppOcrClient;
  }

  /** 上传 PDF 或课表图片，通过 Baidu AI Studio PP-OCR (PP-StructureV3) 解析为结构化周课表与日程 */
  @PostMapping("/ocr-parse")
  public Result<Map<String, Object>> ocrParse(
      @RequestParam("file") MultipartFile file,
      @RequestParam(required = false) String semesterStartDate,
      @RequestParam(defaultValue = "2") Integer weeksAhead)
      throws IOException {
    if (file == null || file.isEmpty()) {
      throw new BusinessException("请先选择 PDF 课表文档或课表图片");
    }
    LocalDate semDate = null;
    if (StringUtils.hasText(semesterStartDate)) {
      try {
        semDate = LocalDate.parse(semesterStartDate.trim());
      } catch (Exception ignored) {
        semDate = null;
      }
    }
    PpOcrClient.OcrDocumentResult ocr =
        ppOcrClient.parseDocument(file.getBytes(), file.getOriginalFilename());
    Map<String, Object> parsed =
        TimetableDocumentParser.parse(ocr, LocalDate.now(), semDate, weeksAhead);
    parsed.put("fileName", file.getOriginalFilename());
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
