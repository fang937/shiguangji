package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import lombok.Data;

/** 跨应用通知读取留痕上报 */
@Data
public class NotificationLogRequest {

  @NotBlank(message = "应用包名不能为空")
  private String packageName;

  /** 应用名称，便于用户自查 */
  private String appName;

  private String title;

  /** 通知正文摘要（客户端自行截断，避免上传完整隐私内容） */
  private String snippet;
}
