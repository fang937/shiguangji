package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import lombok.Data;

/** 设置或修改登录密码请求 */
@Data
public class SetPasswordRequest {

  /** 已有密码时修改需校验原密码；首次设置可留空 */
  private String oldPassword;

  @NotBlank(message = "新密码不能为空")
  @Size(min = 6, max = 32, message = "密码长度需为 6-32 位")
  private String newPassword;
}
