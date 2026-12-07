package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 用户 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("`user`")
public class User extends BaseEntity {

  private String phone;
  private String nickname;
  private String avatar;

  /** 0普通用户 1管理员 */
  private Integer role;

  /** 1正常 0禁用 */
  private Integer status;

  private String pushCid;

  /** 免打扰开始 */
  private LocalTime quietStart;

  /** 免打扰结束 */
  private LocalTime quietEnd;

  private LocalDateTime lastLoginTime;
}
