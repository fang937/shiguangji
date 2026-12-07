package com.smartschedule.dto;

import java.time.LocalDateTime;
import javax.validation.constraints.NotNull;
import lombok.Data;

/** 应用 AI 重排建议（仅调整时间，不改动标题等用户内容） */
@Data
public class ReplanApplyRequest {

  @NotNull(message = "开始时间不能为空")
  private LocalDateTime startTime;

  @NotNull(message = "结束时间不能为空")
  private LocalDateTime endTime;
}
