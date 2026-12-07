package com.smartschedule.dto;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Data;

@Data
public class GrantRequest {

  @NotNull(message = "被授权人不能为空")
  private Long granteeId;

  /** 1忙闲掩码 2完整行程 */
  @NotNull(message = "授权等级不能为空")
  @Min(value = 1, message = "授权等级只能为1或2")
  @Max(value = 2, message = "授权等级只能为1或2")
  private Integer level;

  /** 1允许查看敏感备注 */
  private Integer allowRemark;

  /** 临时共享时长（小时），为空表示长期授权 */
  private Integer durationHours;
}
