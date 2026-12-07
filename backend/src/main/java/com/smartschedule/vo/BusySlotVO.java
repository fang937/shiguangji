package com.smartschedule.vo;

import java.time.LocalDateTime;
import lombok.Data;

/** 忙闲时间区间（授权1掩码视图，不含标题） */
@Data
public class BusySlotVO {

  private LocalDateTime startTime;
  private LocalDateTime endTime;
  private Boolean busy = true;

  /** 授权2才返回 */
  private String title;

  private String location;

  /** 需允许查看备注才返回 */
  private String remark;

  /** 是否已脱敏 */
  private Boolean masked;
}
