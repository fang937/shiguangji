package com.smartschedule.dto;

import java.time.LocalDate;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import lombok.Data;

/** 按周课表空闲时段一键自动编排待办请求 */
@Data
public class AutoArrangeRequest {

  /** 编排起始日期（默认今天） */
  private LocalDate startDate;

  /** 连续编排天数（默认 7 天，1-14） */
  @Min(1)
  @Max(14)
  private Integer days = 7;

  /** true 直接落库为行程，false 仅返回预览建议 */
  private Boolean autoCommit = false;
}
