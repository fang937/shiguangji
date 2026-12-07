package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 行程 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("schedule")
public class Schedule extends BaseEntity {

  private Long userId;
  private String title;
  private String location;
  private BigDecimal longitude;
  private BigDecimal latitude;
  private LocalDateTime startTime;
  private LocalDateTime endTime;

  /** 1硬约束不可改动 0软约束 */
  private Integer hardConstraint;

  /** 0待开始 1进行中 2已完成 3已取消 */
  private Integer status;

  private Long sourceTodoId;

  /** 1AI排程 2手动 3链接复制 4系统日历 */
  private Integer source;

  /** 云端仅存非敏感备注 */
  private String remark;

  /** 1敏感备注仅本机保存 */
  private Integer remarkLocalOnly;

  private Integer remindOffsetMinutes;
  private LocalDateTime remindTime;
  private Integer reminded;
}
