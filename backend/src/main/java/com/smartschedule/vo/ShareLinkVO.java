package com.smartschedule.vo;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;

@Data
public class ShareLinkVO {

  /** 第一条行程的分享码（多条行程时取第一条） */
  private String shareCode;

  /** 链接内全部行程的分享码，顺序与选择顺序一致 */
  private List<String> shareCodes;

  /** 链接包含的行程数量 */
  private Integer count;

  /** smartschedule://share/{code}，多条行程时分享码以逗号分隔 */
  private String link;

  private Integer level;
  private Integer allowRemark;
  private LocalDateTime expireTime;
}
