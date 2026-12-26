package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import lombok.Data;

/** 绑定客户端推送设备标识（UniPush CID）及手机厂商信息 */
@Data
public class PushCidRequest {

  @NotBlank(message = "pushCid 不能为空")
  private String pushCid;

  /** 设备品牌（如 HUAWEI / HONOR / Xiaomi / OPPO / vivo / Meizu） */
  private String brand;

  /** 设备制造商 */
  private String manufacturer;

  /** 手机型号 */
  private String model;

  /** 系统版本或 Android API Level */
  private String osVersion;
}
