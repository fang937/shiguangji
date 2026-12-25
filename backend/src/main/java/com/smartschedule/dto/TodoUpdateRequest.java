package com.smartschedule.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

@Data
public class TodoUpdateRequest {

  private String title;
  private String description;
  private String location;
  private BigDecimal longitude;
  private BigDecimal latitude;
  private LocalDateTime startTime;
  private LocalDateTime deadline;
  private String tag;
  private Integer priority;
  private Integer status;
  private String rrule;

  /** 为 true 时清空开始时间与截止时间 */
  private Boolean clearTime;
}
