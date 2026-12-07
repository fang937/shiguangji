package com.smartschedule.vo;

import java.time.LocalDateTime;
import lombok.Data;

/** 冲突改期方案（提供多种选择） */
@Data
public class ConflictSolutionVO {

  /** shift_earlier / shift_later / next_day */
  private String type;

  private LocalDateTime startTime;
  private LocalDateTime endTime;
  private String description;
}
