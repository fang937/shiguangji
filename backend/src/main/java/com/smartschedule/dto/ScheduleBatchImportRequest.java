package com.smartschedule.dto;

import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import lombok.Data;

/** 批量导入日历行程请求（系统日历 / ICS 解析结果） */
@Data
public class ScheduleBatchImportRequest {

  @NotEmpty(message = "待导入行程不能为空")
  @Size(max = 200, message = "单次最多导入 200 条行程")
  @Valid
  private List<ScheduleCreateRequest> items;
}
