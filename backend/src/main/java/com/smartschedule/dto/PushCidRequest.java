package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import lombok.Data;

/** 绑定客户端推送设备标识（UniPush CID） */
@Data
public class PushCidRequest {

  @NotBlank(message = "pushCid 不能为空")
  private String pushCid;
}
