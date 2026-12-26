package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.algo.SchedulingEngine;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Constants;
import com.smartschedule.dto.CourseBatchSaveRequest;
import com.smartschedule.dto.CourseItemRequest;
import com.smartschedule.dto.ScheduleCreateRequest;
import com.smartschedule.dto.ScheduleQuery;
import com.smartschedule.entity.CourseItem;
import com.smartschedule.entity.Schedule;
import com.smartschedule.entity.Todo;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.CourseItemMapper;
import com.smartschedule.mapper.ScheduleMapper;
import com.smartschedule.mapper.TodoMapper;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.util.CampusScheduleParser;
import com.smartschedule.util.TimetableDocumentParser;
import com.smartschedule.vo.PlanItemVO;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 超级课程表服务：周课表持久化、同步至硬约束行程、跨天自动编排待办 */
@Service
public class TimetableService {

  private final CourseItemMapper courseItemMapper;
  private final UserMapper userMapper;
  private final ScheduleMapper scheduleMapper;
  private final TodoMapper todoMapper;
  private final ScheduleService scheduleService;
  private final SchedulingEngine schedulingEngine;

  public TimetableService(
      CourseItemMapper courseItemMapper,
      UserMapper userMapper,
      ScheduleMapper scheduleMapper,
      TodoMapper todoMapper,
      ScheduleService scheduleService,
      SchedulingEngine schedulingEngine) {
    this.courseItemMapper = courseItemMapper;
    this.userMapper = userMapper;
    this.scheduleMapper = scheduleMapper;
    this.todoMapper = todoMapper;
    this.scheduleService = scheduleService;
    this.schedulingEngine = schedulingEngine;
  }

  public Map<String, Object> getTimetable(Long userId, Integer requestedWeek) {
    User user = userMapper.selectById(userId);
    LocalDate semStart = resolveSemesterStart(user);
    LocalDate today = LocalDate.now();
    int currentWeek = computeWeekNumber(semStart, today);
    int selectedWeek =
        requestedWeek == null ? currentWeek : Math.max(1, Math.min(20, requestedWeek));

    LocalDate weekMonday = semStart.plusWeeks(selectedWeek - 1L);
    List<Map<String, Object>> weekDates = new ArrayList<>();
    String[] labels = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
    for (int d = 0; d < 7; d++) {
      LocalDate date = weekMonday.plusDays(d);
      Map<String, Object> dm = new LinkedHashMap<>();
      dm.put("dayOfWeek", d + 1);
      dm.put("label", labels[d]);
      dm.put("date", date.toString());
      dm.put("shortDate", String.format("%02d/%02d", date.getMonthValue(), date.getDayOfMonth()));
      dm.put("isToday", date.equals(today));
      weekDates.add(dm);
    }

    List<CourseItem> courses =
        courseItemMapper.selectList(
            Wrappers.<CourseItem>lambdaQuery()
                .eq(CourseItem::getUserId, userId)
                .orderByAsc(CourseItem::getDayOfWeek)
                .orderByAsc(CourseItem::getStartPeriod));

    List<Map<String, Object>> courseViews = new ArrayList<>();
    for (CourseItem c : courses) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", c.getId());
      m.put("courseName", c.getCourseName());
      m.put("teacher", c.getTeacher() == null ? "" : c.getTeacher());
      m.put("location", c.getLocation() == null ? "" : c.getLocation());
      m.put("dayOfWeek", c.getDayOfWeek());
      m.put("startPeriod", c.getStartPeriod());
      m.put("endPeriod", c.getEndPeriod());
      m.put("startWeek", c.getStartWeek());
      m.put("endWeek", c.getEndWeek());
      m.put("weekParity", c.getWeekParity() == null ? 0 : c.getWeekParity());
      m.put(
          "color",
          StringUtils.hasText(c.getColor())
              ? c.getColor()
              : TimetableDocumentParser.pickColor(c.getCourseName()));
      m.put("source", c.getSource());
      m.put("remark", c.getRemark() == null ? "" : c.getRemark());
      m.put("inSelectedWeek", isCourseInWeek(c, selectedWeek));
      m.put("conflict", false);
      courseViews.add(m);
    }
    List<String> conflicts = TimetableDocumentParser.detectConflicts(courseViews);

    ScheduleQuery sq = new ScheduleQuery();
    sq.setStartDate(weekMonday);
    sq.setEndDate(weekMonday.plusDays(6));
    List<Schedule> weekSchedules = scheduleService.list(userId, sq);

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("semesterStartDate", semStart.toString());
    out.put("currentWeek", currentWeek);
    out.put("selectedWeek", selectedWeek);
    out.put("totalWeeks", 20);
    out.put("weekDates", weekDates);
    out.put("periodTimes", CampusScheduleParser.getPeriodSlotMetadata());
    out.put("courses", courseViews);
    out.put("weekSchedules", weekSchedules);
    out.put("conflicts", conflicts);
    return out;
  }

  public CourseItem createCourse(Long userId, CourseItemRequest req) {
    validateCourse(req);
    CourseItem item = new CourseItem();
    item.setUserId(userId);
    applyCourseFields(item, req);
    courseItemMapper.insert(item);
    return item;
  }

  public CourseItem updateCourse(Long userId, Long id, CourseItemRequest req) {
    validateCourse(req);
    CourseItem existing = courseItemMapper.selectById(id);
    if (existing == null || !Objects.equals(existing.getUserId(), userId)) {
      throw new BusinessException("课程不存在");
    }
    applyCourseFields(existing, req);
    courseItemMapper.updateById(existing);
    return existing;
  }

  public void deleteCourse(Long userId, Long id) {
    CourseItem existing = courseItemMapper.selectById(id);
    if (existing == null || !Objects.equals(existing.getUserId(), userId)) {
      throw new BusinessException("课程不存在");
    }
    courseItemMapper.deleteById(id);
  }

  public Map<String, Object> updateSemesterStart(Long userId, LocalDate semesterStartDate) {
    if (semesterStartDate == null) {
      throw new BusinessException("开学日期不能为空");
    }
    LocalDate monday = semesterStartDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    User upd = new User();
    upd.setId(userId);
    upd.setSemesterStartDate(monday);
    userMapper.updateById(upd);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("semesterStartDate", monday.toString());
    out.put("currentWeek", computeWeekNumber(monday, LocalDate.now()));
    return out;
  }

  @Transactional(rollbackFor = Exception.class)
  public Map<String, Object> batchSaveCourses(Long userId, CourseBatchSaveRequest req) {
    if (req.getSemesterStartDate() != null) {
      updateSemesterStart(userId, req.getSemesterStartDate());
    }
    if (Boolean.TRUE.equals(req.getReplaceExisting())) {
      courseItemMapper.delete(
          Wrappers.<CourseItem>lambdaQuery().eq(CourseItem::getUserId, userId));
    }

    List<CourseItem> existing =
        courseItemMapper.selectList(
            Wrappers.<CourseItem>lambdaQuery().eq(CourseItem::getUserId, userId));
    Set<String> seen = new HashSet<>();
    for (CourseItem e : existing) {
      seen.add(courseKey(e.getCourseName(), e.getDayOfWeek(), e.getStartPeriod(), e.getEndPeriod(), e.getStartWeek(), e.getEndWeek(), e.getWeekParity()));
    }

    int saved = 0;
    int duplicated = 0;
    for (CourseItemRequest r : req.getCourses()) {
      validateCourse(r);
      String key = courseKey(r.getCourseName(), r.getDayOfWeek(), r.getStartPeriod(), r.getEndPeriod(), r.getStartWeek(), r.getEndWeek(), r.getWeekParity());
      if (seen.contains(key)) {
        duplicated++;
        continue;
      }
      CourseItem item = new CourseItem();
      item.setUserId(userId);
      applyCourseFields(item, r);
      courseItemMapper.insert(item);
      seen.add(key);
      saved++;
    }

    int scheduleImported = 0;
    int scheduleDuplicated = 0;
    if (Boolean.TRUE.equals(req.getSyncToSchedule())) {
      int weeks = req.getWeeksAhead() == null ? 4 : req.getWeeksAhead();
      Map<String, Object> syncRes = syncCoursesToSchedules(userId, weeks);
      scheduleImported = ((Number) syncRes.getOrDefault("imported", 0)).intValue();
      scheduleDuplicated = ((Number) syncRes.getOrDefault("duplicated", 0)).intValue();
    }

    int autoArrangedCount = 0;
    List<PlanItemVO> arrangedItems = List.of();
    if (Boolean.TRUE.equals(req.getAutoArrangeTodos())) {
      Map<String, Object> autoRes = autoArrangeWeek(userId, LocalDate.now(), 7, true);
      autoArrangedCount = ((Number) autoRes.getOrDefault("totalArranged", 0)).intValue();
      @SuppressWarnings("unchecked")
      List<PlanItemVO> list = (List<PlanItemVO>) autoRes.getOrDefault("items", List.of());
      arrangedItems = list;
    }

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("courseSaved", saved);
    out.put("courseDuplicated", duplicated);
    out.put("scheduleImported", scheduleImported);
    out.put("scheduleDuplicated", scheduleDuplicated);
    out.put("autoArrangedCount", autoArrangedCount);
    out.put("arrangedItems", arrangedItems);
    return out;
  }

  /** 将用户超级课程表按单双周规则展开为未来 N 周的硬约束行程 */
  @Transactional(rollbackFor = Exception.class)
  public Map<String, Object> syncCoursesToSchedules(Long userId, int weeksAhead) {
    int weeks = Math.max(1, Math.min(16, weeksAhead));
    User user = userMapper.selectById(userId);
    LocalDate semStart = resolveSemesterStart(user);
    LocalDate today = LocalDate.now();
    List<CourseItem> courses =
        courseItemMapper.selectList(
            Wrappers.<CourseItem>lambdaQuery().eq(CourseItem::getUserId, userId));
    if (courses.isEmpty()) {
      return Map.of("imported", 0, "duplicated", 0, "total", 0);
    }

    List<ScheduleCreateRequest> batch = new ArrayList<>();
    for (CourseItem c : courses) {
      DayOfWeek dow = DayOfWeek.of(Math.max(1, Math.min(7, c.getDayOfWeek())));
      LocalDate firstDate = today.with(TemporalAdjusters.nextOrSame(dow));
      LocalTime st = CampusScheduleParser.getPeriodStart(c.getStartPeriod());
      LocalTime et = CampusScheduleParser.getPeriodEnd(c.getEndPeriod());
      if (!et.isAfter(st)) {
        et = st.plusMinutes(45);
      }
      for (int w = 0; w < weeks; w++) {
        LocalDate target = firstDate.plusWeeks(w);
        int weekNum = computeRawWeekNumber(semStart, target);
        if (weekNum >= 1 && !isCourseInWeek(c, weekNum)) {
          continue;
        }
        ScheduleCreateRequest req = new ScheduleCreateRequest();
        req.setTitle(c.getCourseName());
        req.setLocation(c.getLocation());
        req.setStartTime(LocalDateTime.of(target, st));
        req.setEndTime(LocalDateTime.of(target, et));
        req.setHardConstraint(1);
        req.setSource(4);
        req.setRemindOffsetMinutes(15);
        req.setRemark(
            StringUtils.hasText(c.getTeacher()) ? "授课教师：" + c.getTeacher() : "超级课程表同步");
        batch.add(req);
        if (batch.size() >= 200) break;
      }
      if (batch.size() >= 200) break;
    }

    if (batch.isEmpty()) {
      return Map.of("imported", 0, "duplicated", 0, "total", 0);
    }
    return scheduleService.batchImport(userId, batch);
  }

  /**
   * 跨天 AI 空档自动编排：
   * 读取本周已同步的课程表（硬约束不可覆盖）与现有行程，将所有未排期的待办按优先级与截止时间自动填入空闲时段。
   */
  public Map<String, Object> autoArrangeWeek(
      Long userId, LocalDate startDate, int days, boolean autoCommit) {
    LocalDate start = startDate == null ? LocalDate.now() : startDate;
    int totalDays = Math.max(1, Math.min(14, days));
    LocalDate end = start.plusDays(totalDays - 1L);

    // 找出已经被安排过的 todoId
    List<Schedule> linked =
        scheduleMapper.selectList(
            Wrappers.<Schedule>lambdaQuery()
                .eq(Schedule::getUserId, userId)
                .isNotNull(Schedule::getSourceTodoId)
                .ne(Schedule::getStatus, Constants.SCHEDULE_CANCELED));
    Set<Long> scheduledTodoIds = new HashSet<>();
    for (Schedule s : linked) {
      if (s.getSourceTodoId() != null) scheduledTodoIds.add(s.getSourceTodoId());
    }

    List<Todo> rawTodos =
        todoMapper.selectList(
            Wrappers.<Todo>lambdaQuery()
                .eq(Todo::getUserId, userId)
                .in(Todo::getStatus, List.of(Constants.TODO_PENDING, Constants.TODO_POSTPONED))
                .orderByDesc(Todo::getPriority)
                .orderByAsc(Todo::getDeadline));
    List<Todo> pool = new ArrayList<>();
    for (Todo t : rawTodos) {
      if (!scheduledTodoIds.contains(t.getId())) {
        pool.add(t);
      }
    }

    List<PlanItemVO> allProposals = new ArrayList<>();
    Set<Long> placed = new HashSet<>();
    LocalDateTime now = LocalDateTime.now();

    for (int d = 0; d < totalDays && placed.size() < pool.size(); d++) {
      LocalDate day = start.plusDays(d);
      ScheduleQuery sq = new ScheduleQuery();
      sq.setStartDate(day);
      sq.setEndDate(day);
      List<Schedule> daySchedules = scheduleService.list(userId, sq);

      List<Todo> candidates = new ArrayList<>();
      for (Todo t : pool) {
        if (placed.contains(t.getId())) continue;
        // 截止日期若已早于该天开始则跳过（除非这是第一天且还没彻底过期）
        if (t.getDeadline() != null && t.getDeadline().isBefore(now)) continue;
        if (t.getDeadline() != null && t.getDeadline().toLocalDate().isBefore(day)) continue;
        candidates.add(t);
      }
      if (candidates.isEmpty()) continue;

      List<PlanItemVO> dayPlan = schedulingEngine.plan(candidates, daySchedules, day);
      for (PlanItemVO vo : dayPlan) {
        if (Boolean.TRUE.equals(vo.getConflict())) continue; // 自动编排严格避让硬约束课程与已有行程
        allProposals.add(vo);
        if (vo.getTodoId() != null) {
          placed.add(vo.getTodoId());
        }
      }
    }

    if (autoCommit && !allProposals.isEmpty()) {
      scheduleService.confirm(userId, allProposals);
    }

    int remaining = 0;
    for (Todo t : pool) {
      if (!placed.contains(t.getId()) && !(t.getDeadline() != null && t.getDeadline().isBefore(now))) {
        remaining++;
      }
    }

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("startDate", start.toString());
    out.put("endDate", end.toString());
    out.put("days", totalDays);
    out.put("totalArranged", allProposals.size());
    out.put("unplacedCount", remaining);
    out.put("committed", autoCommit);
    out.put("items", allProposals);
    return out;
  }

  private void validateCourse(CourseItemRequest req) {
    if (req.getDayOfWeek() == null || req.getDayOfWeek() < 1 || req.getDayOfWeek() > 7) {
      throw new BusinessException("星期需在 1-7 之间");
    }
    if (req.getStartPeriod() == null
        || req.getEndPeriod() == null
        || req.getStartPeriod() < 1
        || req.getEndPeriod() > 12
        || req.getEndPeriod() < req.getStartPeriod()) {
      throw new BusinessException("节次范围不合法（需为 1-12 且结束节次不小于开始节次）");
    }
    int sw = req.getStartWeek() == null ? 1 : req.getStartWeek();
    int ew = req.getEndWeek() == null ? 16 : req.getEndWeek();
    if (sw < 1 || ew > 25 || ew < sw) {
      throw new BusinessException("周次范围不合法（需为 1-25 且结束周不小于起始周）");
    }
  }

  private void applyCourseFields(CourseItem item, CourseItemRequest req) {
    item.setCourseName(req.getCourseName().trim());
    item.setTeacher(req.getTeacher() == null ? "" : req.getTeacher().trim());
    item.setLocation(req.getLocation() == null ? "" : req.getLocation().trim());
    item.setDayOfWeek(req.getDayOfWeek());
    item.setStartPeriod(req.getStartPeriod());
    item.setEndPeriod(req.getEndPeriod());
    item.setStartWeek(req.getStartWeek() == null ? 1 : req.getStartWeek());
    item.setEndWeek(req.getEndWeek() == null ? 16 : req.getEndWeek());
    item.setWeekParity(req.getWeekParity() == null ? 0 : req.getWeekParity());
    item.setColor(
        StringUtils.hasText(req.getColor())
            ? req.getColor().trim()
            : TimetableDocumentParser.pickColor(req.getCourseName()));
    item.setSource(StringUtils.hasText(req.getSource()) ? req.getSource().trim() : "manual");
    item.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
  }

  private LocalDate resolveSemesterStart(User user) {
    if (user != null && user.getSemesterStartDate() != null) {
      return user.getSemesterStartDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
    return LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
  }

  private int computeRawWeekNumber(LocalDate semStart, LocalDate date) {
    long weeks = ChronoUnit.WEEKS.between(semStart, date);
    return (int) weeks + 1;
  }

  private int computeWeekNumber(LocalDate semStart, LocalDate date) {
    return Math.max(1, Math.min(20, computeRawWeekNumber(semStart, date)));
  }

  private boolean isCourseInWeek(CourseItem c, int weekNum) {
    int sw = c.getStartWeek() == null ? 1 : c.getStartWeek();
    int ew = c.getEndWeek() == null ? 16 : c.getEndWeek();
    if (weekNum < sw || weekNum > ew) return false;
    int p = c.getWeekParity() == null ? 0 : c.getWeekParity();
    if (p == 1 && weekNum % 2 == 0) return false;
    if (p == 2 && weekNum % 2 != 0) return false;
    return true;
  }

  private String courseKey(
      String name, Integer dow, Integer sp, Integer ep, Integer sw, Integer ew, Integer parity) {
    return String.valueOf(name).trim().toLowerCase()
        + "|"
        + dow
        + "|"
        + sp
        + "|"
        + ep
        + "|"
        + (sw == null ? 1 : sw)
        + "|"
        + (ew == null ? 16 : ew)
        + "|"
        + (parity == null ? 0 : parity);
  }
}
