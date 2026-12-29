package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.Constants;
import com.smartschedule.entity.Schedule;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.ScheduleMapper;
import com.smartschedule.mapper.UserMapper;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** 提醒扫描：临近 → 快迟到 → 已超时 三级递进提醒 - 免打扰时段内不推送，顺延到时段结束后继续； - 同一行程同一级别只推一次（Redis 记录已推级别，2 天后自动清理）。 */
@Slf4j
@Service
public class ReminderService {

  private static final String STAGE_KEY_PREFIX = "reminder:stage:";
  private static final int STAGE_APPROACHING = 1;
  private static final int STAGE_URGENT = 2;
  private static final int STAGE_OVERDUE = 3;

  /** 提前 5 分钟进入“快迟到”级别 */
  private static final int URGENT_MINUTES = 5;

  /** 超过开始时间 15 分钟判定“已超时” */
  private static final int OVERDUE_MINUTES = 15;

  private final ScheduleMapper scheduleMapper;
  private final UserMapper userMapper;
  private final PushService pushService;
  private final SmsService smsService;
  private final StringRedisTemplate redisTemplate;

  public ReminderService(
      ScheduleMapper scheduleMapper,
      UserMapper userMapper,
      PushService pushService,
      SmsService smsService,
      StringRedisTemplate redisTemplate) {
    this.scheduleMapper = scheduleMapper;
    this.userMapper = userMapper;
    this.pushService = pushService;
    this.smsService = smsService;
    this.redisTemplate = redisTemplate;
  }

  @Scheduled(
      fixedDelayString = "${smart-schedule.reminder.scan-interval-millis:60000}",
      initialDelay = 15000)
  public void scan() {
    LocalDateTime now = LocalDateTime.now();
    List<Schedule> candidates =
        scheduleMapper.selectList(
            Wrappers.<Schedule>lambdaQuery()
                .eq(Schedule::getStatus, Constants.SCHEDULE_PENDING)
                .ge(Schedule::getEndTime, now.minusHours(1))
                .le(Schedule::getStartTime, now.plusHours(2)));
    for (Schedule schedule : candidates) {
      User user = userMapper.selectById(schedule.getUserId());
      if (user == null) {
        continue;
      }
      int stage = resolveStage(schedule, now);
      if (stage == 0 || inQuietHours(user, now)) {
        continue;
      }
      String key = STAGE_KEY_PREFIX + schedule.getId();
      int sent = readSentStage(key);
      if (stage <= sent) {
        continue;
      }
      // 收件箱落库后再标记。避免客户端一收到 WebSocket 就读到旧状态。
      Runnable markReminded = () -> {
        if (schedule.getReminded() == null || schedule.getReminded() == 0) {
          scheduleMapper.update(
              null,
              Wrappers.<Schedule>lambdaUpdate()
                  .eq(Schedule::getId, schedule.getId())
                  .eq(Schedule::getUserId, schedule.getUserId())
                  .eq(Schedule::getStartTime, schedule.getStartTime())
                  .eq(Schedule::getStatus, Constants.SCHEDULE_PENDING)
                  .set(Schedule::getReminded, 1));
        }
      };
      var delivered = pushService.push(
          schedule.getUserId(), "reminder", buildPayload(schedule, stage), markReminded);
      if (delivered.getId() == null) markReminded.run();
      // 仅超时级别补发短信，避免日常提醒打扰
      if (stage == STAGE_OVERDUE && smsService.isEnabled()) {
        smsService.sendReminder(
            user.getPhone(),
            schedule.getTitle(),
            schedule.getStartTime() == null ? "" : schedule.getStartTime().toString());
      }
      redisTemplate.opsForValue().set(key, String.valueOf(stage), Duration.ofDays(2));
    }
  }

  /** 计算当前应推送的提醒级别：0 无需提醒，3 已超时 */
  private int resolveStage(Schedule schedule, LocalDateTime now) {
    if (schedule.getStartTime() == null) {
      return 0;
    }
    // 提前量为 0 表示用户选择「不提醒」
    if (schedule.getRemindOffsetMinutes() != null && schedule.getRemindOffsetMinutes() <= 0) {
      return 0;
    }
    LocalDateTime start = schedule.getStartTime();
    LocalDateTime remindTime =
        schedule.getRemindTime() != null
            ? schedule.getRemindTime()
            : start.minusMinutes(
                schedule.getRemindOffsetMinutes() == null ? 15 : schedule.getRemindOffsetMinutes());
    if (!now.isBefore(start.plusMinutes(OVERDUE_MINUTES))) {
      return STAGE_OVERDUE;
    }
    if (!now.isBefore(start.minusMinutes(URGENT_MINUTES))) {
      return STAGE_URGENT;
    }
    if (!now.isBefore(remindTime)) {
      return STAGE_APPROACHING;
    }
    return 0;
  }

  private int readSentStage(String key) {
    String value = redisTemplate.opsForValue().get(key);
    if (value == null) {
      return 0;
    }
    try {
      return Integer.parseInt(value);
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  private Map<String, Object> buildPayload(Schedule schedule, int stage) {
    Map<String, Object> payload = new HashMap<>();
    payload.put("scheduleId", schedule.getId());
    payload.put("title", schedule.getTitle());
    payload.put("location", schedule.getLocation());
    payload.put("startTime", schedule.getStartTime());
    payload.put("stage", stage);
    payload.put("stageText", stageText(stage));
    payload.put("message", messageOf(schedule, stage));
    return payload;
  }

  private String stageText(int stage) {
    return switch (stage) {
      case STAGE_APPROACHING -> "临近提醒";
      case STAGE_URGENT -> "快迟到";
      default -> "已超时";
    };
  }

  private String messageOf(Schedule schedule, int stage) {
    return switch (stage) {
      case STAGE_APPROACHING -> "行程即将开始，请准备出发：" + schedule.getTitle();
      case STAGE_URGENT -> "还有不到 5 分钟，别迟到：" + schedule.getTitle();
      default -> "行程已超时，是否延后或放弃：" + schedule.getTitle();
    };
  }

  boolean inQuietHours(User user, LocalDateTime now) {
    if (user == null || now == null) {
      return false;
    }
    LocalTime start = user.getQuietStart();
    LocalTime end = user.getQuietEnd();
    if (start == null || end == null) {
      return false;
    }
    String mode =
        user.getQuietMode() == null || user.getQuietMode().isBlank()
            ? "daily"
            : user.getQuietMode().trim();
    LocalDate today = now.toLocalDate();
    LocalTime nowTime = now.toLocalTime();
    LocalDate startDate = user.getQuietStartDate();
    LocalDate endDate = user.getQuietEndDate();

    switch (mode) {
      case "single_day":
        if (startDate == null || start.equals(end)) {
          return false;
        }
        LocalDateTime singleStart = startDate.atTime(start);
        LocalDateTime singleEnd =
            start.isBefore(end) ? startDate.atTime(end) : startDate.plusDays(1).atTime(end);
        return !now.isBefore(singleStart) && now.isBefore(singleEnd);
      case "multi_day_continuous":
        if (startDate == null) {
          return false;
        }
        LocalDate effectiveEndDate = endDate == null ? startDate : endDate;
        LocalDateTime contStart = startDate.atTime(start);
        LocalDateTime contEnd = effectiveEndDate.atTime(end);
        if (!contEnd.isAfter(contStart)) {
          return false;
        }
        return !now.isBefore(contStart) && now.isBefore(contEnd);
      case "multi_day_daily":
        if (startDate == null) {
          return false;
        }
        LocalDate rangeEnd = endDate == null ? startDate : endDate;
        if (today.isBefore(startDate) || today.isAfter(rangeEnd)) {
          return false;
        }
        return matchesDailyTimeRange(nowTime, start, end);
      case "daily":
      default:
        return matchesDailyTimeRange(nowTime, start, end);
    }
  }

  private boolean matchesDailyTimeRange(LocalTime now, LocalTime start, LocalTime end) {
    if (start.equals(end)) {
      return false;
    }
    if (start.isBefore(end)) {
      return !now.isBefore(start) && now.isBefore(end);
    }
    // 跨天，如 23:00 - 07:00
    return !now.isBefore(start) || now.isBefore(end);
  }
}
