package com.smartschedule.dto;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import lombok.Data;

/** 单门课程创建/编辑请求 */
@Data
public class CourseItemRequest {

  @NotBlank(message = "课程名称不能为空")
  private String courseName;

  private String teacher;
  private String location;

  @NotNull(message = "请选择星期")
  @Min(1)
  @Max(7)
  private Integer dayOfWeek;

  @NotNull(message = "请选择开始节次")
  @Min(1)
  @Max(12)
  private Integer startPeriod;

  @NotNull(message = "请选择结束节次")
  @Min(1)
  @Max(12)
  private Integer endPeriod;

  @Min(1)
  @Max(25)
  private Integer startWeek = 1;

  @Min(1)
  @Max(25)
  private Integer endWeek = 16;

  /** 0每周 1单周 2双周 */
  @Min(0)
  @Max(2)
  private Integer weekParity = 0;

  private String color;
  private String source;
  private String remark;
}
