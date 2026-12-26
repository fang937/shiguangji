package com.smartschedule.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.smartschedule.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 超级课程表周课程实体 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("course_item")
public class CourseItem extends BaseEntity {

  private Long userId;
  private String courseName;
  private String teacher;
  private String location;

  /** 星期：1=周一 .. 7=周日 */
  private Integer dayOfWeek;

  /** 开始节次：1..12 */
  private Integer startPeriod;

  /** 结束节次：1..12 */
  private Integer endPeriod;

  /** 起始周（默认 1） */
  private Integer startWeek;

  /** 结束周（默认 16） */
  private Integer endWeek;

  /** 0=每周, 1=单周, 2=双周 */
  private Integer weekParity;

  /** 卡片配色（Hex） */
  private String color;

  /** 来源：manual / ppocr / text */
  private String source;

  private String remark;
}
