package com.smartschedule.dto;

import java.time.LocalDate;
import java.util.List;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

@Data
public class TodoQuery {

  private long current = 1;
  private long size = 10;
  private String tag;
  private Integer status;

  /** 多状态查询（如待办列表同时展示待办与已延期），传入时优先于 status */
  private List<Integer> statuses;

  /** 排序方式：recent 按创建时间倒序（首页速览用），默认按优先级+截止时间 */
  private String sort;

  private String keyword;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
  private LocalDate startDate;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
  private LocalDate endDate;
}
