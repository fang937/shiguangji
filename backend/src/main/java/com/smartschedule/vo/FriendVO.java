package com.smartschedule.vo;

import java.time.LocalDateTime;
import lombok.Data;

@Data
public class FriendVO {

  private Long friendshipId;
  private Long friendId;
  private String nickname;
  private String phone;
  private String avatar;

  /** 0待确认 1已同意 2已拒绝 */
  private Integer status;

  private LocalDateTime createTime;
}
