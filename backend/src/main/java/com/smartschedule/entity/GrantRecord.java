package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 授权记录（两级好友授权 + 临时共享） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("grant_record")
public class GrantRecord extends BaseEntity {

  /** 授权人（行程所有者） */
  private Long grantorId;

  /** 被授权人 */
  private Long granteeId;

  /** 1忙闲掩码 2完整行程 */
  private Integer level;

  /** 1允许查看敏感备注 */
  private Integer allowRemark;

  /** 临时共享到期时间，空为长期 */
  private LocalDateTime expireTime;

  /** 0生效 1已撤回 2已过期 */
  private Integer status;
}
