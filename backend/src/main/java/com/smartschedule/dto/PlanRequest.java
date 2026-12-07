package com.smartschedule.dto;

import java.time.LocalDate;
import lombok.Data;

@Data
public class PlanRequest {

  /** 排程日期，默认今天 */
  private LocalDate date;
}
