package com.smartschedule.dto;

import java.time.LocalTime;
import lombok.Data;

@Data
public class UserUpdateRequest {

  private String nickname;
  private String avatar;

  /** 免打扰开始，如 23:00 */
  private LocalTime quietStart;

  /** 免打扰结束，如 07:00 */
  private LocalTime quietEnd;

  private String pushCid;
}
