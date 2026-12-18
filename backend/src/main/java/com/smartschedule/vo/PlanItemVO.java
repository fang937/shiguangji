package com.smartschedule.vo;

import java.time.LocalDateTime;
import lombok.Data;

/** AI 排程建议项（需用户确认后才写入行程） */
@Data
public class PlanItemVO {

  private Long todoId;
  private String title;
  private String location;
  private LocalDateTime startTime;
  private LocalDateTime endTime;
  private Integer priority;

  /** 排程说明，如“高优先级优先安排” */
  private String reason;

  /** 是否与已有行程时间冲突（仍可导入，前端展示「冲突」标记） */
  private Boolean conflict;
}
