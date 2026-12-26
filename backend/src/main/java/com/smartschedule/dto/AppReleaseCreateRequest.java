package com.smartschedule.dto;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import lombok.Data;

/** 管理员发布 APP 新版本请求 */
@Data
public class AppReleaseCreateRequest {

  /** 平台：默认 android */
  private String platform = "android";

  @NotBlank(message = "版本号不能为空")
  private String versionName;

  @NotNull(message = "版本码不能为空")
  @Min(value = 1, message = "版本码必须大于 0")
  private Integer versionCode;

  /** 包类型：wgt（热更新）或 apk（整包） */
  @NotBlank(message = "包类型不能为空")
  private String pkgType;

  @NotBlank(message = "下载地址不能为空")
  private String downloadUrl;

  private Long fileSize;
  private String sha256;
  private String releaseNotes;

  /** 1强制更新 0普通更新 */
  private Integer forceUpdate = 0;

  /** 低于该版本码强制更新，0表示不限制 */
  private Integer minSupportedVersionCode = 0;

  /** 是否立即广播通知在线客户端检查更新（默认 true） */
  private Boolean notifyOnline = true;
}
