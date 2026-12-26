package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.algo.CommuteEstimator;
import com.smartschedule.algo.SchedulingEngine;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Constants;
import com.smartschedule.config.SmartScheduleProperties;
import com.smartschedule.dto.ScheduleCreateRequest;
import com.smartschedule.dto.ScheduleQuery;
import com.smartschedule.entity.Schedule;
import com.smartschedule.entity.Todo;
import com.smartschedule.mapper.ScheduleMapper;
import com.smartschedule.util.IcsCalendarParser;
import com.smartschedule.vo.ConflictSolutionVO;
import com.smartschedule.vo.PlanItemVO;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 行程业务：增删改查、AI 排程建议、冲突多方案 */
@Service
public class ScheduleService {

  private final ScheduleMapper scheduleMapper;
  private final TodoService todoService;
  private final SchedulingEngine schedulingEngine;
  private final CommuteEstimator commuteEstimator;
  private final SmartScheduleProperties properties;

  public ScheduleService(
      ScheduleMapper scheduleMapper,
      TodoService todoService,
      SchedulingEngine schedulingEngine,
      CommuteEstimator commuteEstimator,
      SmartScheduleProperties properties) {
    this.scheduleMapper = scheduleMapper;
    this.todoService = todoService;
    this.schedulingEngine = schedulingEngine;
    this.commuteEstimator = commuteEstimator;
    this.properties = properties;
  }

  public Schedule create(Long userId, ScheduleCreateRequest request) {
    validateTime(request.getStartTime(), request.getEndTime());
    // 行程去重：标题 + 时间 + 地点完全一致时不再重复落库
    Schedule duplicate =
        findDuplicate(
            userId,
            request.getTitle(),
            request.getStartTime(),
            request.getEndTime(),
            request.getLocation());
    if (duplicate != null) {
      return duplicate;
    }
    Schedule schedule = new Schedule();
    schedule.setUserId(userId);
    applyFields(schedule, request);
    schedule.setStatus(Constants.SCHEDULE_PENDING);
    scheduleMapper.insert(schedule);
    return schedule;
  }

  /** 批量导入日历行程（自动去重并统计导入/重复/跳过数量） */
  @Transactional(rollbackFor = Exception.class)
  public Map<String, Object> batchImport(Long userId, List<ScheduleCreateRequest> items) {
    if (items == null || items.isEmpty()) {
      throw new BusinessException("待导入行程列表不能为空");
    }
    int imported = 0;
    int duplicated = 0;
    int skipped = 0;
    List<Schedule> saved = new ArrayList<>();
    for (ScheduleCreateRequest item : items) {
      if (item == null
          || !StringUtils.hasText(item.getTitle())
          || item.getStartTime() == null
          || item.getEndTime() == null
          || !item.getEndTime().isAfter(item.getStartTime())) {
        skipped++;
        continue;
      }
      Schedule existing =
          findDuplicate(
              userId,
              item.getTitle(),
              item.getStartTime(),
              item.getEndTime(),
              item.getLocation());
      if (existing != null) {
        duplicated++;
        continue;
      }
      if (item.getSource() == null) {
        item.setSource(4);
      }
      Schedule schedule = new Schedule();
      schedule.setUserId(userId);
      applyFields(schedule, item);
      schedule.setStatus(Constants.SCHEDULE_PENDING);
      scheduleMapper.insert(schedule);
      saved.add(schedule);
      imported++;
    }
    Map<String, Object> summary = new LinkedHashMap<>();
    summary.put("total", items.size());
    summary.put("imported", imported);
    summary.put("duplicated", duplicated);
    summary.put("skipped", skipped);
    summary.put("items", saved);
    return summary;
  }

  /** 解析标准 iCalendar (.ics) 文本并批量导入为本人行程 */
  @Transactional(rollbackFor = Exception.class)
  public Map<String, Object> importIcs(Long userId, String icsContent) {
    List<ScheduleCreateRequest> parsed = IcsCalendarParser.parse(icsContent);
    if (parsed.isEmpty()) {
      throw new BusinessException("未在 .ics 文件中解析到有效日历事件（VEVENT）");
    }
    if (parsed.size() > 200) {
      parsed = parsed.subList(0, 200);
    }
    return batchImport(userId, parsed);
  }

  public List<Schedule> list(Long userId, ScheduleQuery query) {
    LocalDate start = query.getStartDate() == null ? LocalDate.now() : query.getStartDate();
    LocalDate end = query.getEndDate() == null ? start : query.getEndDate();
    if (end.isBefore(start)) {
      throw new BusinessException("结束日期不能早于开始日期");
    }
    return scheduleMapper.selectList(
        Wrappers.<Schedule>lambdaQuery()
            .eq(Schedule::getUserId, userId)
            .ge(Schedule::getStartTime, start.atStartOfDay())
            .lt(Schedule::getStartTime, end.plusDays(1).atStartOfDay())
            .orderByAsc(Schedule::getStartTime));
  }

  public Schedule get(Long userId, Long id) {
    Schedule schedule = scheduleMapper.selectById(id);
    if (schedule == null || !Objects.equals(schedule.getUserId(), userId)) {
      throw new BusinessException("行程不存在");
    }
    return schedule;
  }

  public Schedule update(Long userId, Long id, ScheduleCreateRequest request) {
    validateTime(request.getStartTime(), request.getEndTime());
    Schedule schedule = get(userId, id);
    applyFields(schedule, request);
    scheduleMapper.updateById(schedule);
    return schedule;
  }

  public void delete(Long userId, Long id) {
    get(userId, id);
    scheduleMapper.deleteById(id);
  }

  public Schedule complete(Long userId, Long id) {
    Schedule schedule = get(userId, id);
    schedule.setStatus(Constants.SCHEDULE_DONE);
    scheduleMapper.updateById(schedule);
    return schedule;
  }

  public Schedule cancel(Long userId, Long id) {
    Schedule schedule = get(userId, id);
    schedule.setStatus(Constants.SCHEDULE_CANCELED);
    scheduleMapper.updateById(schedule);
    return schedule;
  }

  /** AI 排程建议（只返回建议，用户确认后才写入） */
  public List<PlanItemVO> plan(Long userId, LocalDate date) {
    LocalDate planDate = date == null ? LocalDate.now() : date;
    List<Schedule> existing = listByDay(userId, planDate);
    // 已排入行程的待办不再重复生成建议，避免重复导入与时间顺延
    List<Long> scheduledTodoIds =
        existing.stream()
            .map(Schedule::getSourceTodoId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    List<Todo> todos =
        todoService.listByDate(userId, planDate).stream()
            .filter(todo -> !scheduledTodoIds.contains(todo.getId()))
            .toList();
    return schedulingEngine.plan(todos, existing, planDate);
  }

  /** 用户确认排程建议，批量落库为软约束行程 */
  @Transactional(rollbackFor = Exception.class)
  public List<Schedule> confirm(Long userId, List<PlanItemVO> items) {
    List<Schedule> created = new ArrayList<>();
    for (PlanItemVO item : items) {
      if (item.getStartTime() == null || item.getEndTime() == null) {
        continue;
      }
      // 去重：同一待办已排过行程，或与已有行程标题+时间+地点完全一致时跳过
      if (item.getTodoId() != null && hasScheduleOfTodo(userId, item.getTodoId())) {
        continue;
      }
      if (findDuplicate(
              userId, item.getTitle(), item.getStartTime(), item.getEndTime(), item.getLocation())
          != null) {
        continue;
      }
      Schedule schedule = new Schedule();
      schedule.setUserId(userId);
      schedule.setTitle(item.getTitle());
      schedule.setLocation(item.getLocation());
      schedule.setStartTime(item.getStartTime());
      schedule.setEndTime(item.getEndTime());
      schedule.setHardConstraint(0);
      schedule.setStatus(Constants.SCHEDULE_PENDING);
      schedule.setSource(1);
      schedule.setSourceTodoId(item.getTodoId());
      schedule.setRemarkLocalOnly(0);
      int offset = properties.getReminder().getDefaultOffsetMinutes();
      schedule.setRemindOffsetMinutes(offset);
      schedule.setRemindTime(item.getStartTime().minusMinutes(offset));
      schedule.setReminded(0);
      scheduleMapper.insert(schedule);
      created.add(schedule);
    }
    return created;
  }

  /** 冲突改期方案 */
  public List<ConflictSolutionVO> conflictSolutions(Long userId, Long id) {
    Schedule target = get(userId, id);
    List<Schedule> sameDay = listByDay(userId, target.getStartTime().toLocalDate());
    return schedulingEngine.conflictSolutions(target, sameDay);
  }

  /** 通勤时长预估（本地按直线距离估算） */
  public int commuteMinutes(
      BigDecimal fromLng, BigDecimal fromLat, BigDecimal toLng, BigDecimal toLat) {
    return commuteEstimator.estimateCommuteMinutes(fromLng, fromLat, toLng, toLat);
  }

  /** 按通勤时长给出前置提醒建议：路程多少分钟，就提前多少分钟提醒出发 */
  public Map<String, Object> commuteSuggestion(
      Long userId, Long id, BigDecimal fromLng, BigDecimal fromLat) {
    Schedule schedule = get(userId, id);
    int commute =
        commuteEstimator.estimateCommuteMinutes(
            fromLng, fromLat, schedule.getLongitude(), schedule.getLatitude());
    int offset = Math.min(Math.max(commute, 5), 120);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("commuteMinutes", commute);
    result.put("suggestOffsetMinutes", offset);
    result.put(
        "remindTime",
        schedule.getStartTime() == null ? null : schedule.getStartTime().minusMinutes(offset));
    return result;
  }

  /** 超时/地点异常后的重排建议：从当前时间之后找最近可用时段（不落库） */
  public Map<String, Object> proposeReplan(Long userId, Long id) {
    Schedule schedule = get(userId, id);
    if (schedule.getStartTime() == null || schedule.getEndTime() == null) {
      return null;
    }
    long minutes = Duration.between(schedule.getStartTime(), schedule.getEndTime()).toMinutes();
    int duration = (int) Math.min(Math.max(minutes, 15), 180);
    LocalDateTime now = LocalDateTime.now();
    for (int dayOffset = 0; dayOffset < 3; dayOffset++) {
      LocalDate date = now.toLocalDate().plusDays(dayOffset);
      LocalDateTime dayStart = date.atTime(8, 0);
      if (dayStart.isBefore(now.plusMinutes(30))) {
        dayStart = now.plusMinutes(30).withSecond(0).withNano(0);
      }
      LocalDateTime dayEnd = date.atTime(22, 0);
      LocalDateTime slot = findFreeSlot(userId, dayStart, dayEnd, duration, id);
      if (slot != null) {
        Map<String, Object> proposal = new LinkedHashMap<>();
        proposal.put("scheduleId", schedule.getId());
        proposal.put("title", schedule.getTitle());
        proposal.put("originalStart", schedule.getStartTime());
        proposal.put("originalEnd", schedule.getEndTime());
        proposal.put("proposedStart", slot);
        proposal.put("proposedEnd", slot.plusMinutes(duration));
        proposal.put("reason", "原时段已超时或有冲突，已顺延到最近空闲时段");
        return proposal;
      }
    }
    return null;
  }

  /** 用户确认后应用重排时间，并重新计算提醒 */
  public Schedule applyReplan(Long userId, Long id, LocalDateTime start, LocalDateTime end) {
    validateTime(start, end);
    Schedule schedule = get(userId, id);
    schedule.setStartTime(start);
    schedule.setEndTime(end);
    int offset =
        schedule.getRemindOffsetMinutes() == null
            ? properties.getReminder().getDefaultOffsetMinutes()
            : schedule.getRemindOffsetMinutes();
    schedule.setRemindOffsetMinutes(offset);
    // 提前量为 0 表示「不提醒」，不生成提醒时间
    schedule.setRemindTime(offset <= 0 ? null : start.minusMinutes(offset));
    schedule.setReminded(0);
    schedule.setStatus(Constants.SCHEDULE_PENDING);
    scheduleMapper.updateById(schedule);
    return schedule;
  }

  /** 在 [windowStart, windowEnd] 内找不与既有行程冲突的时段 */
  private LocalDateTime findFreeSlot(
      Long userId,
      LocalDateTime windowStart,
      LocalDateTime windowEnd,
      int duration,
      Long excludeId) {
    List<Schedule> sameDay = listByDay(userId, windowStart.toLocalDate());
    LocalDateTime cursor = windowStart;
    while (!cursor.plusMinutes(duration).isAfter(windowEnd)) {
      final LocalDateTime candidateStart = cursor;
      final LocalDateTime candidateEnd = cursor.plusMinutes(duration);
      boolean conflict =
          sameDay.stream()
              .filter(s -> !Objects.equals(s.getId(), excludeId))
              .anyMatch(
                  s ->
                      s.getStartTime() != null
                          && s.getEndTime() != null
                          && candidateStart.isBefore(s.getEndTime().plusMinutes(5))
                          && s.getStartTime().isBefore(candidateEnd.plusMinutes(5)));
      if (!conflict) {
        return cursor;
      }
      cursor = cursor.plusMinutes(15);
    }
    return null;
  }

  private List<Schedule> listByDay(Long userId, LocalDate date) {
    return scheduleMapper.selectList(
        Wrappers.<Schedule>lambdaQuery()
            .eq(Schedule::getUserId, userId)
            .ne(Schedule::getStatus, Constants.SCHEDULE_CANCELED)
            .ge(Schedule::getStartTime, date.atStartOfDay())
            .lt(Schedule::getStartTime, date.plusDays(1).atStartOfDay())
            .orderByAsc(Schedule::getStartTime));
  }

  private void applyFields(Schedule schedule, ScheduleCreateRequest request) {
    schedule.setTitle(request.getTitle());
    schedule.setLocation(request.getLocation());
    schedule.setLongitude(request.getLongitude());
    schedule.setLatitude(request.getLatitude());
    schedule.setStartTime(request.getStartTime());
    schedule.setEndTime(request.getEndTime());
    schedule.setHardConstraint(
        request.getHardConstraint() == null ? 0 : request.getHardConstraint());
    schedule.setSource(request.getSource() == null ? 2 : request.getSource());
    // 敏感备注仅存本机，云端留空
    if (Objects.equals(request.getRemarkLocalOnly(), 1)) {
      schedule.setRemark(null);
      schedule.setRemarkLocalOnly(1);
    } else {
      schedule.setRemark(request.getRemark());
      schedule.setRemarkLocalOnly(0);
    }
    int offset =
        request.getRemindOffsetMinutes() == null
            ? properties.getReminder().getDefaultOffsetMinutes()
            : request.getRemindOffsetMinutes();
    schedule.setRemindOffsetMinutes(offset);
    // 提前量为 0 表示「不提醒」，不生成提醒时间
    schedule.setRemindTime(
        request.getStartTime() == null || offset <= 0
            ? null
            : request.getStartTime().minusMinutes(offset));
    schedule.setReminded(0);
  }

  /** 行程去重：同一用户下标题 + 起止时间 + 地点完全一致的未取消行程视为同一条 */
  private Schedule findDuplicate(
      Long userId, String title, LocalDateTime start, LocalDateTime end, String location) {
    if (!StringUtils.hasText(title) || start == null || end == null) {
      return null;
    }
    List<Schedule> candidates =
        scheduleMapper.selectList(
            Wrappers.<Schedule>lambdaQuery()
                .eq(Schedule::getUserId, userId)
                .eq(Schedule::getTitle, title.trim())
                .eq(Schedule::getStartTime, start)
                .eq(Schedule::getEndTime, end)
                .ne(Schedule::getStatus, Constants.SCHEDULE_CANCELED)
                .orderByDesc(Schedule::getId));
    for (Schedule candidate : candidates) {
      String existingLocation = candidate.getLocation() == null ? "" : candidate.getLocation().trim();
      String newLocation = location == null ? "" : location.trim();
      if (existingLocation.equals(newLocation)) {
        return candidate;
      }
    }
    return null;
  }

  /** 该待办是否已经排过行程（未取消） */
  private boolean hasScheduleOfTodo(Long userId, Long todoId) {
    return scheduleMapper.selectCount(
            Wrappers.<Schedule>lambdaQuery()
                .eq(Schedule::getUserId, userId)
                .eq(Schedule::getSourceTodoId, todoId)
                .ne(Schedule::getStatus, Constants.SCHEDULE_CANCELED))
        > 0;
  }

  private void validateTime(LocalDateTime start, LocalDateTime end) {
    if (start == null || end == null) {
      throw new BusinessException("行程开始与结束时间不能为空");
    }
    if (!end.isAfter(start)) {
      throw new BusinessException("结束时间必须晚于开始时间");
    }
  }
}
