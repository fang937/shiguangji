package com.smartschedule.ai;

import java.time.LocalDateTime;
import lombok.Data;

/** AI 解析结果 */
@Data
public class ParsedTodo {

  private String title;
  private String description;
  private String location;
  private LocalDateTime deadline;
  private LocalDateTime startTime;
  private LocalDateTime endTime;

  /** 学习/生活/工作/出行 */
  private String tag;

  /** 事件类型：会议/快递/课程/预约/缴费/面试/订票/其他 */
  private String eventType;

  /** 1高置信 2低置信 */
  private Integer confidence;

  /** 原始置信度 0~1 */
  private Double score;
}
