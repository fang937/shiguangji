package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 行程分享记录（单向复制链接） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("share_record")
public class ShareRecord extends BaseEntity {

  /** 分享人 */
  private Long userId;

  private Long scheduleId;
  private String shareCode;

  /** 1忙闲 2完整 */
  private Integer level;

  /** 1允许查看敏感备注 */
  private Integer allowRemark;

  private LocalDateTime expireTime;
  private Integer usedCount;

  /** 0有效 1失效 */
  private Integer status;
}
