package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 好友关系 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("friendship")
public class Friendship extends BaseEntity {

  /** 发起方 */
  private Long userId;

  /** 接收方 */
  private Long friendId;

  /** 0待确认 1已同意 2已拒绝 */
  private Integer status;
}
