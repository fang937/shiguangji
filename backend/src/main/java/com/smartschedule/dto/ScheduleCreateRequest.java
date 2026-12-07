package com.smartschedule.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ScheduleCreateRequest {

  @NotBlank(message = "标题不能为空")
  private String title;

  private String location;
  private BigDecimal longitude;
  private BigDecimal latitude;

  @NotNull(message = "开始时间不能为空")
  private LocalDateTime startTime;

  @NotNull(message = "结束时间不能为空")
  private LocalDateTime endTime;

  /** 1硬约束不可改动 0软约束 */
  private Integer hardConstraint;

  /** 云端备注（非敏感） */
  private String remark;

  /** 1表示备注为敏感内容，仅存本机，云端置空 */
  private Integer remarkLocalOnly;

  private Integer remindOffsetMinutes;

  /** 1AI排程 2手动 3链接复制 4系统日历 */
  private Integer source;
}
