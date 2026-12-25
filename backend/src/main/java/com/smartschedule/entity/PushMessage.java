package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 推送消息与站内通知记录（持久化，确保离线/切号后仍可查收与跳转） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("push_message")
public class PushMessage extends BaseEntity {

  private Long userId;
  private Long senderId;

  /**
   * 消息类型：reminder / share_link / friend_request / friend_accepted / friend_rejected /
   * grant_changed / grant_revoked / schedule_replan / system
   */
  private String type;

  private String title;
  private String content;

  /** 结构化负载 JSON（如分享链接、行程 ID、好友 ID 等） */
  private String payload;

  /** 0未读 1已读 */
  private Integer isRead;

  private LocalDateTime readTime;

  /** 投递渠道：ws / unipush / inbox（逗号分隔） */
  private String pushChannel;
}
