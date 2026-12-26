package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import lombok.Data;

/** 手机号 + 密码登录请求 */
@Data
public class PasswordLoginRequest {

  @NotBlank(message = "手机号不能为空")
  @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
  private String phone;

  @NotBlank(message = "密码不能为空")
  @Size(min = 6, max = 32, message = "密码长度需为 6-32 位")
  private String password;
}
