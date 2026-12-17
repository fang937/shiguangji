package com.smartschedule.algo;

import com.smartschedule.entity.Schedule;
import com.smartschedule.entity.Todo;
import com.smartschedule.vo.ConflictSolutionVO;
import com.smartschedule.vo.PlanItemVO;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;

/** 时空排程算法： 硬约束锁定不可移动 -> 按优先级排序 -> 找最早可用空档 -> 预留通勤与休息缓冲 -> 冲突多方案 */
@Service
public class SchedulingEngine {

  private static final LocalTime WINDOW_START = LocalTime.of(8, 0);
  private static final LocalTime WINDOW_END = LocalTime.of(22, 0);
  private static final int DEFAULT_DURATION_MINUTES = 60;
  private static final int MAX_DURATION_MINUTES = 180;
  private static final int BUFFER_MINUTES = 15;
  private static final int STEP_MINUTES = 15;

  private final AmapClient amapClient;

  public SchedulingEngine(AmapClient amapClient) {
    this.amapClient = amapClient;
  }

  /** 生成排程建议（不落库，需用户确认） */
  public List<PlanItemVO> plan(List<Todo> todos, List<Schedule> fixedSchedules, LocalDate date) {
    List<PlanItemVO> plans = new ArrayList<>();
    LocalDateTime windowStart = LocalDateTime.of(date, WINDOW_START);
    LocalDateTime windowEnd = LocalDateTime.of(date, WINDOW_END);

    List<TimeRange> occupied = new ArrayList<>();
    // 已存在的行程均占用时间（硬约束不再移动，软约束由用户确认后才落库）
    for (Schedule schedule : fixedSchedules) {
      if (schedule.getStartTime() != null && schedule.getEndTime() != null) {
        occupied.add(new TimeRange(schedule.getStartTime(), schedule.getEndTime()));
      }
    }

    List<Todo> sorted = new ArrayList<>(todos);
    sorted.sort(
        Comparator.comparing((Todo t) -> t.getPriority() == null ? 1 : t.getPriority())
            .reversed()
            .thenComparing(t -> t.getDeadline() == null ? LocalDateTime.MAX : t.getDeadline()));

    // 开始时间落在当天可排时段内的待办视为用户指定了固定时间，优先按原时间落位
    List<Todo> fixedTodos =
        sorted.stream()
            .filter(todo -> isFixedTime(todo, date))
            .sorted(Comparator.comparing(Todo::getStartTime))
            .toList();
    List<Todo> flexibleTodos =
        sorted.stream().filter(todo -> !isFixedTime(todo, date)).toList();

    Todo previousTodo = null;
    LocalDateTime previousEnd = null;

    for (Todo todo : fixedTodos) {
      int duration = estimateDuration(todo);
      LocalDateTime slot = todo.getStartTime();
      LocalDateTime end = slot.plusMinutes(duration);
      String reason = "按你设定的开始时间安排";
      if (overlapsAny(slot, end, occupied)) {
        // 与已有行程冲突时顺延到最近空闲时段；排不下则保留原时间并标注冲突，不再直接丢弃
        LocalDateTime latestEnd = effectiveLatestEnd(todo, windowStart, windowEnd);
        LocalDateTime shifted =
            findFreeSlot(
                slot.isBefore(windowStart) ? windowStart : slot, latestEnd, duration, occupied);
        if (shifted != null) {
          slot = shifted;
          end = slot.plusMinutes(duration);
          reason = "原定时间与已有行程冲突，已顺延到 " + slot.toLocalTime() + " 安排";
        } else {
          reason = "原定时间与已有行程冲突，仍按原时间保留";
        }
      }
      occupied.add(new TimeRange(slot, end));
      occupied.add(new TimeRange(end, end.plusMinutes(BUFFER_MINUTES)));
      plans.add(buildPlanItem(todo, slot, end, reason));
      previousTodo = todo;
      previousEnd = end;
    }

    for (Todo todo : flexibleTodos) {
      int duration = estimateDuration(todo);
      LocalDateTime latestEnd = effectiveLatestEnd(todo, windowStart, windowEnd);
      // 与上一项之间预留通勤时间与休息缓冲
      LocalDateTime earliestStart = windowStart;
      if (previousEnd != null) {
        int gap = Math.max(commuteMinutes(previousTodo, todo), BUFFER_MINUTES);
        LocalDateTime candidate = previousEnd.plusMinutes(gap);
        if (candidate.isAfter(windowStart)) {
          earliestStart = candidate;
        }
      }

      LocalDateTime slot = findFreeSlot(earliestStart, latestEnd, duration, occupied);
      if (slot == null) {
        continue;
      }
      LocalDateTime end = slot.plusMinutes(duration);
      occupied.add(new TimeRange(slot, end));
      occupied.add(new TimeRange(end, end.plusMinutes(BUFFER_MINUTES)));

      plans.add(buildPlanItem(todo, slot, end, buildReason(todo, previousTodo)));

      previousTodo = todo;
      previousEnd = end;
    }
    return plans;
  }

  /** 开始时间落在计划当天可排时段（08:00-22:00）内才视为用户指定的固定时间 */
  private boolean isFixedTime(Todo todo, LocalDate date) {
    LocalDateTime start = todo.getStartTime();
    if (start == null || !start.toLocalDate().equals(date)) {
      return false;
    }
    LocalTime time = start.toLocalTime();
    return !time.isBefore(WINDOW_START) && time.isBefore(WINDOW_END);
  }

  /** 计划截止边界：取窗口结束时间与待办截止时间中较早者（截止时间早于窗口开始则忽略） */
  private LocalDateTime effectiveLatestEnd(
      Todo todo, LocalDateTime windowStart, LocalDateTime windowEnd) {
    LocalDateTime deadline = todo.getDeadline();
    if (deadline != null && deadline.isAfter(windowStart) && deadline.isBefore(windowEnd)) {
      return deadline;
    }
    return windowEnd;
  }

  private PlanItemVO buildPlanItem(
      Todo todo, LocalDateTime slot, LocalDateTime end, String reason) {
    PlanItemVO vo = new PlanItemVO();
    vo.setTodoId(todo.getId());
    vo.setTitle(todo.getTitle());
    vo.setLocation(todo.getLocation());
    vo.setStartTime(slot);
    vo.setEndTime(end);
    vo.setPriority(todo.getPriority());
    vo.setReason(reason);
    return vo;
  }

  private boolean overlapsAny(LocalDateTime start, LocalDateTime end, List<TimeRange> occupied) {
    return occupied.stream().anyMatch(range -> overlaps(start, end, range.start, range.end));
  }

  /** 冲突改期方案：提前 / 延后 / 次日同时段 */
  public List<ConflictSolutionVO> conflictSolutions(Schedule target, List<Schedule> schedules) {
    List<ConflictSolutionVO> solutions = new ArrayList<>();
    if (target.getStartTime() == null || target.getEndTime() == null) {
      return solutions;
    }
    Duration duration = Duration.between(target.getStartTime(), target.getEndTime());
    List<Schedule> conflicts = new ArrayList<>();
    for (Schedule other : schedules) {
      if (Objects.equals(other.getId(), target.getId())) {
        continue;
      }
      if (overlaps(
          target.getStartTime(), target.getEndTime(), other.getStartTime(), other.getEndTime())) {
        conflicts.add(other);
      }
    }
    if (conflicts.isEmpty()) {
      return solutions;
    }

    LocalDateTime earliestStart =
        conflicts.stream()
            .map(Schedule::getStartTime)
            .filter(Objects::nonNull)
            .min(LocalDateTime::compareTo)
            .orElse(target.getStartTime());
    LocalDateTime latestEnd =
        conflicts.stream()
            .map(Schedule::getEndTime)
            .filter(Objects::nonNull)
            .max(LocalDateTime::compareTo)
            .orElse(target.getEndTime());

    // 方案1：提前到冲突开始之前
    LocalDateTime earlierStart = earliestStart.minusMinutes(BUFFER_MINUTES).minus(duration);
    if (earlierStart.toLocalTime().isAfter(WINDOW_START)) {
      solutions.add(
          solution("shift_earlier", earlierStart, earlierStart.plus(duration), "提前到冲突开始前"));
    }
    // 方案2：延后到冲突结束之后
    LocalDateTime laterStart = latestEnd.plusMinutes(BUFFER_MINUTES);
    if (laterStart.plus(duration).toLocalTime().isBefore(WINDOW_END)) {
      solutions.add(solution("shift_later", laterStart, laterStart.plus(duration), "顺延到冲突结束后"));
    }
    // 方案3：次日同时段
    LocalDateTime nextDayStart = target.getStartTime().plusDays(1);
    solutions.add(solution("next_day", nextDayStart, nextDayStart.plus(duration), "改到次日同一时间"));
    return solutions;
  }

  private ConflictSolutionVO solution(
      String type, LocalDateTime start, LocalDateTime end, String description) {
    ConflictSolutionVO vo = new ConflictSolutionVO();
    vo.setType(type);
    vo.setStartTime(start);
    vo.setEndTime(end);
    vo.setDescription(description);
    return vo;
  }

  private LocalDateTime findFreeSlot(
      LocalDateTime windowStart, LocalDateTime latestEnd, int duration, List<TimeRange> occupied) {
    LocalDateTime cursor = windowStart;
    while (!cursor.plusMinutes(duration).isAfter(latestEnd)) {
      LocalDateTime candidateStart = cursor;
      LocalDateTime candidateEnd = cursor.plusMinutes(duration);
      boolean conflict =
          occupied.stream()
              .anyMatch(range -> overlaps(candidateStart, candidateEnd, range.start, range.end));
      if (!conflict) {
        return cursor;
      }
      cursor = cursor.plusMinutes(STEP_MINUTES);
    }
    return null;
  }

  private boolean overlaps(
      LocalDateTime aStart, LocalDateTime aEnd, LocalDateTime bStart, LocalDateTime bEnd) {
    if (aStart == null || aEnd == null || bStart == null || bEnd == null) {
      return false;
    }
    return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
  }

  private int estimateDuration(Todo todo) {
    if (todo.getStartTime() != null && todo.getDeadline() != null) {
      long minutes = Duration.between(todo.getStartTime(), todo.getDeadline()).toMinutes();
      if (minutes > 0) {
        return (int) Math.min(minutes, MAX_DURATION_MINUTES);
      }
    }
    return DEFAULT_DURATION_MINUTES;
  }

  private int commuteMinutes(Todo from, Todo to) {
    if (from == null || from.getLongitude() == null || to == null || to.getLongitude() == null) {
      return BUFFER_MINUTES;
    }
    return amapClient.estimateCommuteMinutes(
        from.getLongitude(), from.getLatitude(), to.getLongitude(), to.getLatitude());
  }

  private String buildReason(Todo todo, Todo previous) {
    if (Objects.equals(todo.getPriority(), 3)) {
      return "高优先级优先安排";
    }
    if (previous != null
        && todo.getLocation() != null
        && todo.getLocation().equals(previous.getLocation())) {
      return "同区域任务顺路合并";
    }
    if (todo.getDeadline() != null) {
      return "按截止时间就近安排";
    }
    return "按优先级顺延安排";
  }

  private record TimeRange(LocalDateTime start, LocalDateTime end) {}
}
