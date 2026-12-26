package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import lombok.Data;

@Data
public class LoginRequest {

  @NotBlank(message = "手机号不能为空")
  @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
  private String phone;

  @NotBlank(message = "验证码不能为空")
  private String code;

  /** 可选：验证码登录/首次注册时同步设置登录密码 */
  private String password;
}
