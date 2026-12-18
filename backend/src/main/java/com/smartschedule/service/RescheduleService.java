package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.Constants;
import com.smartschedule.entity.Schedule;
import com.smartschedule.mapper.ScheduleMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** 异常兜底：软约束行程超时后，自动生成重排建议并推送，用户确认后才会改动行程。 */
@Slf4j
@Service
public class RescheduleService {

  private static final String DEDUPE_PREFIX = "replan:sent:";
  private static final int OVERDUE_MINUTES = 15;
  private static final int MAX_PER_SCAN = 20;

  private final ScheduleMapper scheduleMapper;
  private final ScheduleService scheduleService;
  private final PushService pushService;
  private final StringRedisTemplate redisTemplate;

  public RescheduleService(
      ScheduleMapper scheduleMapper,
      ScheduleService scheduleService,
      PushService pushService,
      StringRedisTemplate redisTemplate) {
    this.scheduleMapper = scheduleMapper;
    this.scheduleService = scheduleService;
    this.pushService = pushService;
    this.redisTemplate = redisTemplate;
  }

  @Scheduled(
      fixedDelayString = "${smart-schedule.replan.scan-interval-millis:60000}",
      initialDelay = 25000)
  public void scan() {
    LocalDateTime now = LocalDateTime.now();
    List<Schedule> overdue =
        scheduleMapper.selectList(
            Wrappers.<Schedule>lambdaQuery()
                .eq(Schedule::getStatus, Constants.SCHEDULE_PENDING)
                .eq(Schedule::getHardConstraint, 0)
                .lt(Schedule::getStartTime, now.minusMinutes(OVERDUE_MINUTES))
                .gt(Schedule::getStartTime, now.minusHours(6))
                .orderByAsc(Schedule::getStartTime)
                // 多取一些候选，避免已推送过的旧行程占满窗口、导致新行程一直轮不到
                .last("limit 200"));
    int pushed = 0;
    for (Schedule schedule : overdue) {
      if (pushed >= MAX_PER_SCAN) {
        break;
      }
      String key = DEDUPE_PREFIX + schedule.getId();
      if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
        continue;
      }
      try {
        Map<String, Object> proposal =
            scheduleService.proposeReplan(schedule.getUserId(), schedule.getId());
        if (proposal == null) {
          continue;
        }
        proposal.put(
            "message", "行程「" + schedule.getTitle() + "」已超时，建议改到 " + proposal.get("proposedStart"));
        pushService.push(schedule.getUserId(), "schedule_replan", proposal);
        redisTemplate.opsForValue().set(key, "1", Duration.ofDays(1));
        pushed++;
        log.info(
            "生成重排建议 scheduleId={}, proposedStart={}",
            schedule.getId(),
            proposal.get("proposedStart"));
      } catch (Exception e) {
        log.warn("重排建议生成失败 scheduleId={}: {}", schedule.getId(), e.getMessage());
      }
    }
  }
}
