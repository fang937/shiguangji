package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CopyShareRequest {

  /** 分享码，或完整链接 smartschedule://share/{code} */
  @NotBlank(message = "分享码不能为空")
  private String shareCode;
}
