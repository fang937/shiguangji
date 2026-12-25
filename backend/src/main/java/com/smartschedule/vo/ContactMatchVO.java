package com.smartschedule.vo;

import lombok.Data;

/** 手机通讯录匹配结果 */
@Data
public class ContactMatchVO {

  /** 通讯录中记录的姓名 */
  private String contactName;

  /** 脱敏手机号（用于展示） */
  private String phone;

  /** 清洗后的 11 位手机号（用于发短信邀请或发起申请） */
  private String normalizedPhone;

  /** 是否已注册拾光集账号 */
  private boolean registered;

  private Long userId;
  private Long friendshipId;
  private String nickname;
  private String avatar;

  /**
   * 关系状态：
   * NONE（可添加）、PENDING_SENT（已申请）、PENDING_RECEIVED（待我同意）、FRIEND（已是好友）、UNREGISTERED（未注册）
   */
  private String relationStatus;
}
