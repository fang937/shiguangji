package com.smartschedule.dto;

import java.util.List;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ShareCreateRequest {

  /** 单个行程（与 scheduleIds 二选一，兼容原有调用） */
  private Long scheduleId;

  /** 多个行程：一次链接可分享多条行程 */
  private List<Long> scheduleIds;

  @NotNull(message = "分享等级不能为空")
  @Min(value = 1, message = "分享等级只能为1或2")
  @Max(value = 2, message = "分享等级只能为1或2")
  private Integer level;

  /** 1允许查看敏感备注 */
  private Integer allowRemark;

  /** 链接有效期（小时），为空表示长期 */
  private Integer expireHours;
}
