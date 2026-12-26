package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.Result;
import com.smartschedule.dto.PlanRequest;
import com.smartschedule.dto.ReplanApplyRequest;
import com.smartschedule.dto.ScheduleBatchImportRequest;
import com.smartschedule.dto.ScheduleCreateRequest;
import com.smartschedule.dto.ScheduleIcsImportRequest;
import com.smartschedule.dto.ScheduleQuery;
import com.smartschedule.entity.Schedule;
import com.smartschedule.service.ScheduleService;
import com.smartschedule.vo.ConflictSolutionVO;
import com.smartschedule.vo.PlanItemVO;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import javax.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/schedule")
public class ScheduleController {

  private final ScheduleService scheduleService;

  public ScheduleController(ScheduleService scheduleService) {
    this.scheduleService = scheduleService;
  }

  @PostMapping
  public Result<Schedule> create(@Valid @RequestBody ScheduleCreateRequest request) {
    return Result.ok(scheduleService.create(StpUtil.getLoginIdAsLong(), request));
  }

  /** 批量导入日历行程（手机系统日历 / ICS 解析后的结构化列表，自动去重） */
  @PostMapping("/import")
  public Result<Map<String, Object>> batchImport(
      @Valid @RequestBody ScheduleBatchImportRequest request) {
    return Result.ok(scheduleService.batchImport(StpUtil.getLoginIdAsLong(), request.getItems()));
  }

  /** 直接解析并导入标准 iCalendar (.ics) 文本 */
  @PostMapping("/import-ics")
  public Result<Map<String, Object>> importIcs(
      @Valid @RequestBody ScheduleIcsImportRequest request) {
    return Result.ok(scheduleService.importIcs(StpUtil.getLoginIdAsLong(), request.getContent()));
  }

  @GetMapping
  public Result<List<Schedule>> list(ScheduleQuery query) {
    return Result.ok(scheduleService.list(StpUtil.getLoginIdAsLong(), query));
  }

  @GetMapping("/{id}")
  public Result<Schedule> get(@PathVariable Long id) {
    return Result.ok(scheduleService.get(StpUtil.getLoginIdAsLong(), id));
  }

  @PutMapping("/{id}")
  public Result<Schedule> update(
      @PathVariable Long id, @Valid @RequestBody ScheduleCreateRequest request) {
    return Result.ok(scheduleService.update(StpUtil.getLoginIdAsLong(), id, request));
  }

  @DeleteMapping("/{id}")
  public Result<Void> delete(@PathVariable Long id) {
    scheduleService.delete(StpUtil.getLoginIdAsLong(), id);
    return Result.ok();
  }

  @PostMapping("/{id}/complete")
  public Result<Schedule> complete(@PathVariable Long id) {
    return Result.ok(scheduleService.complete(StpUtil.getLoginIdAsLong(), id));
  }

  @PostMapping("/{id}/cancel")
  public Result<Schedule> cancel(@PathVariable Long id) {
    return Result.ok(scheduleService.cancel(StpUtil.getLoginIdAsLong(), id));
  }

  /** AI 排程建议（不落库） */
  @PostMapping("/plan")
  public Result<List<PlanItemVO>> plan(@RequestBody(required = false) PlanRequest request) {
    LocalDate date = request == null ? null : request.getDate();
    return Result.ok(scheduleService.plan(StpUtil.getLoginIdAsLong(), date));
  }

  /** 用户确认排程建议后落库 */
  @PostMapping("/confirm")
  public Result<List<Schedule>> confirm(@RequestBody List<PlanItemVO> items) {
    return Result.ok(scheduleService.confirm(StpUtil.getLoginIdAsLong(), items));
  }

  /** 冲突改期方案（提前/延后/次日） */
  @GetMapping("/{id}/conflicts")
  public Result<List<ConflictSolutionVO>> conflicts(@PathVariable Long id) {
    return Result.ok(scheduleService.conflictSolutions(StpUtil.getLoginIdAsLong(), id));
  }

  /** 通勤时长预估（本地按直线距离估算） */
  @GetMapping("/commute")
  public Result<Integer> commute(
      @RequestParam BigDecimal fromLng,
      @RequestParam BigDecimal fromLat,
      @RequestParam BigDecimal toLng,
      @RequestParam BigDecimal toLat) {
    return Result.ok(scheduleService.commuteMinutes(fromLng, fromLat, toLng, toLat));
  }

  /** 前置提醒建议：路程多少分钟就提前多少分钟提醒出发 */
  @GetMapping("/{id}/commute")
  public Result<Map<String, Object>> commuteSuggestion(
      @PathVariable Long id, @RequestParam BigDecimal fromLng, @RequestParam BigDecimal fromLat) {
    return Result.ok(
        scheduleService.commuteSuggestion(StpUtil.getLoginIdAsLong(), id, fromLng, fromLat));
  }

  /** 超时/异常后的 AI 重排建议（不落库，需用户确认） */
  @PostMapping("/{id}/replan")
  public Result<Map<String, Object>> replan(@PathVariable Long id) {
    return Result.ok(scheduleService.proposeReplan(StpUtil.getLoginIdAsLong(), id));
  }

  /** 用户确认应用重排时间 */
  @PostMapping("/{id}/apply-replan")
  public Result<Schedule> applyReplan(
      @PathVariable Long id, @Valid @RequestBody ReplanApplyRequest request) {
    return Result.ok(
        scheduleService.applyReplan(
            StpUtil.getLoginIdAsLong(), id, request.getStartTime(), request.getEndTime()));
  }
}
