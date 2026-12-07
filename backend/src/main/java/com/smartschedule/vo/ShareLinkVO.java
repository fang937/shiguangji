package com.smartschedule.vo;

import java.time.LocalDateTime;
import lombok.Data;

@Data
public class ShareLinkVO {

  private String shareCode;

  /** smartschedule://share/{code} */
  private String link;

  private Integer level;
  private Integer allowRemark;
  private LocalDateTime expireTime;
}
