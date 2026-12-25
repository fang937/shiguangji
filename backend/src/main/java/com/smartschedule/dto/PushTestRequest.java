package com.smartschedule.dto;

import lombok.Data;

/** 发送测试推送请求（字段均可空，缺省使用演示文案） */
@Data
public class PushTestRequest {

  private String title;
  private String content;
}
