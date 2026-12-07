package com.smartschedule.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import javax.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class TodoCreateRequest {

  @NotBlank(message = "标题不能为空")
  private String title;

  private String description;
  private String location;
  private BigDecimal longitude;
  private BigDecimal latitude;
  private LocalDateTime startTime;
  private LocalDateTime deadline;

  /** 学习/生活/工作/出行 */
  private String tag;

  /** 1低 2中 3高 */
  private Integer priority;

  /** 1高置信 2低置信 */
  private Integer confidence;

  /** 1通知抓取 2手动 3语音 4链接复制 */
  private Integer source;

  /** 周期规则，如 FREQ=WEEKLY;INTERVAL=1;BYDAY=WE */
  private String rrule;
}
