package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.smartschedule.common.BaseEntity;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.util.StringUtils;

/** 用户 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("`user`")
public class User extends BaseEntity {

  private String phone;
  private String nickname;
  private String avatar;

  /** 登录密码哈希（不对外返回） */
  @JsonIgnore
  private String passwordHash;

  /** 0普通用户 1管理员 */
  private Integer role;

  /** 1正常 0禁用 */
  private Integer status;

  private String pushCid;

  /** 免打扰开始 */
  private LocalTime quietStart;

  /** 免打扰结束 */
  private LocalTime quietEnd;

  /** 免打扰模式：daily/single_day/multi_day_continuous/multi_day_daily */
  private String quietMode;

  /** 免打扰开始日期 */
  private LocalDate quietStartDate;

  /** 免打扰结束日期 */
  private LocalDate quietEndDate;

  /** 当前学期第一周周一日期（用于超级课程表周次换算） */
  private LocalDate semesterStartDate;

  private LocalDateTime lastLoginTime;

  /** 前端用于判断当前账号是否已设置登录密码 */
  public boolean isHasPassword() {
    return StringUtils.hasText(passwordHash);
  }
}
