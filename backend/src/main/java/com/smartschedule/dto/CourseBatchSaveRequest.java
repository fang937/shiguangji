package com.smartschedule.dto;

import java.time.LocalDate;
import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import lombok.Data;

/** 批量导入课程至超级课程表（可选同步未来行程与自动编排待办） */
@Data
public class CourseBatchSaveRequest {

  @NotEmpty(message = "课程列表不能为空")
  @Size(max = 120, message = "单次最多导入 120 门课程")
  @Valid
  private List<CourseItemRequest> courses;

  /** 学期第一周周一日期 */
  private LocalDate semesterStartDate;

  /** true 则清空原有课程表后整体替换 */
  private Boolean replaceExisting = false;

  /** 是否同步展开为未来几周的硬约束行程 */
  private Boolean syncToSchedule = true;

  @Min(1)
  @Max(16)
  private Integer weeksAhead = 4;

  /** 是否同步后立即将待办 AI 自动编排进本周空闲时段 */
  private Boolean autoArrangeTodos = false;
}
