package com.smartschedule.vo;

import lombok.Data;

@Data
public class StatsVO {

  private long userCount;
  private long todoCount;
  private long scheduleCount;

  /** AI识别成功率（高置信待办占比） */
  private double aiSuccessRate;

  /** 今日有访问行为的活跃用户数 */
  private long activeUserCount;

  private long accessLogCount;
}
