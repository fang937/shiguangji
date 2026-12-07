package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/** 访问操作日志（好友查看、跨应用读取、加入行程等留痕） */
@Data
@TableName("access_log")
public class AccessLog implements Serializable {

  @TableId(type = IdType.AUTO)
  private Long id;

  /** 被访问者 */
  private Long userId;

  /** 访问者 */
  private Long visitorId;

  /** read_busy/read_detail/read_remark/copy_schedule/notification_read */
  private String action;

  private String targetType;
  private Long targetId;
  private String detail;
  private String ip;

  @TableField(fill = FieldFill.INSERT)
  private LocalDateTime createTime;
}
