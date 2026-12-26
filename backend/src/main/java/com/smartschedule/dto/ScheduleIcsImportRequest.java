package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import lombok.Data;

/** 导入标准 iCalendar (.ics) 文本请求 */
@Data
public class ScheduleIcsImportRequest {

  @NotBlank(message = "日历 .ics 内容不能为空")
  private String content;
}
