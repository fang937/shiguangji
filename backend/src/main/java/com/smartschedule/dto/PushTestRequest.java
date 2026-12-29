package com.smartschedule.dto;

import lombok.Data;

/** 发送测试推送请求（字段均可空，缺省使用演示文案） */
@Data
public class PushTestRequest {

  /** 可选分类或类型：share / share_link / reminder / social / grant_changed / system */
  private String type;
  private String title;
  private String content;
}
