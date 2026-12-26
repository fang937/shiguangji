package com.smartschedule.dto;

import java.time.LocalDate;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import lombok.Data;

/** 学习通 / 教务课表 / 校园作业 DDL 智能解析请求（纯自研解析，不调用第三方 Muse 服务） */
@Data
public class CampusParseRequest {

  @NotBlank(message = "请粘贴学习通/教务课表/作业通知内容")
  private String rawText;

  /** 来源提示：auto / chaoxing / jwxt / wakeup */
  private String sourceType = "auto";

  /** 学期第一周周一日期（用于判断单双周，不填默认本周一） */
  private LocalDate semesterStartDate;

  /** 课程表向后展开周数（1=本周，2=未来2周，最多8周） */
  @Min(1)
  @Max(8)
  private Integer weeksAhead = 2;
}
