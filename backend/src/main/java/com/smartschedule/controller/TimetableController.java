package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.Result;
import com.smartschedule.dto.AutoArrangeRequest;
import com.smartschedule.dto.CourseBatchSaveRequest;
import com.smartschedule.dto.CourseItemRequest;
import com.smartschedule.entity.CourseItem;
import com.smartschedule.service.TimetableService;
import java.time.LocalDate;
import java.util.Map;
import javax.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 超级课程表周视图、课程管理与一键 AI 空档自动编排接口 */
@RestController
@RequestMapping("/api/timetable")
public class TimetableController {

  private final TimetableService timetableService;

  public TimetableController(TimetableService timetableService) {
    this.timetableService = timetableService;
  }

  @GetMapping
  public Result<Map<String, Object>> getTimetable(
      @RequestParam(required = false) Integer week) {
    return Result.ok(timetableService.getTimetable(StpUtil.getLoginIdAsLong(), week));
  }

  @PostMapping("/courses")
  public Result<CourseItem> createCourse(@Valid @RequestBody CourseItemRequest request) {
    return Result.ok(timetableService.createCourse(StpUtil.getLoginIdAsLong(), request));
  }

  @PutMapping("/courses/{id}")
  public Result<CourseItem> updateCourse(
      @PathVariable Long id, @Valid @RequestBody CourseItemRequest request) {
    return Result.ok(timetableService.updateCourse(StpUtil.getLoginIdAsLong(), id, request));
  }

  @DeleteMapping("/courses/{id}")
  public Result<Void> deleteCourse(@PathVariable Long id) {
    timetableService.deleteCourse(StpUtil.getLoginIdAsLong(), id);
    return Result.ok();
  }

  @PostMapping("/courses/batch")
  public Result<Map<String, Object>> batchSave(
      @Valid @RequestBody CourseBatchSaveRequest request) {
    return Result.ok(timetableService.batchSaveCourses(StpUtil.getLoginIdAsLong(), request));
  }

  @PutMapping("/semester")
  public Result<Map<String, Object>> updateSemester(
      @RequestBody Map<String, Object> body) {
    Object raw = body == null ? null : body.get("semesterStartDate");
    LocalDate date = raw == null ? LocalDate.now() : LocalDate.parse(String.valueOf(raw));
    return Result.ok(timetableService.updateSemesterStart(StpUtil.getLoginIdAsLong(), date));
  }

  @PostMapping("/sync-schedules")
  public Result<Map<String, Object>> syncSchedules(
      @RequestParam(defaultValue = "4") Integer weeksAhead) {
    return Result.ok(timetableService.syncCoursesToSchedules(StpUtil.getLoginIdAsLong(), weeksAhead));
  }

  @PostMapping("/auto-arrange")
  public Result<Map<String, Object>> autoArrange(
      @RequestBody(required = false) @Valid AutoArrangeRequest request) {
    LocalDate start = request == null ? null : request.getStartDate();
    int days = request == null || request.getDays() == null ? 7 : request.getDays();
    boolean autoCommit = request != null && Boolean.TRUE.equals(request.getAutoCommit());
    return Result.ok(
        timetableService.autoArrangeWeek(StpUtil.getLoginIdAsLong(), start, days, autoCommit));
  }
}
