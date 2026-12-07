package com.smartschedule.dto;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ShareCreateRequest {

  @NotNull(message = "行程不能为空")
  private Long scheduleId;

  @NotNull(message = "分享等级不能为空")
  @Min(value = 1, message = "分享等级只能为1或2")
  @Max(value = 2, message = "分享等级只能为1或2")
  private Integer level;

  /** 1允许查看敏感备注 */
  private Integer allowRemark;

  /** 链接有效期（小时），为空表示长期 */
  private Integer expireHours;
}
