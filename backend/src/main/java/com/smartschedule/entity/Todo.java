package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 待办任务 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("todo")
public class Todo extends BaseEntity {

  private Long userId;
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

  /** 0待办 1完成 2延期 3放弃 */
  private Integer status;

  /** 1高置信 2低置信 */
  private Integer confidence;

  /** 1通知抓取 2手动 3语音 4链接复制 */
  private Integer source;

  private String hashFingerprint;
  private String rrule;
  private Long parentId;
  private LocalDateTime completedTime;
}
