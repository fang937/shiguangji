package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ShareSendRequest {

  /** 分享码，或完整链接 smartschedule://share/{code}（多条行程以逗号分隔） */
  @NotBlank(message = "分享码不能为空")
  private String shareCode;

  /** 接收链接的好友用户 ID */
  @NotNull(message = "好友不能为空")
  private Long friendId;
}
