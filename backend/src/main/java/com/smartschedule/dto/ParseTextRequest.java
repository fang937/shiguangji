package com.smartschedule.dto;

import javax.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ParseTextRequest {

  @NotBlank(message = "文本内容不能为空")
  private String text;
}
