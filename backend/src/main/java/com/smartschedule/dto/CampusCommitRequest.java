package com.smartschedule.dto;

import java.time.LocalDateTime;
import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import lombok.Data;

/** 校园/学习通解析结果批量落库请求 */
@Data
public class CampusCommitRequest {

  @NotEmpty(message = "请至少选择一条待导入的校园日程")
  @Size(max = 200, message = "单次最多导入 200 条")
  @Valid
  private List<CampusItem> items;

  @Data
  public static class CampusItem {
    @NotBlank(message = "标题不能为空")
    private String title;

    /** course / homework / exam */
    private String kind;

    /** schedule / todo / both */
    private String importAs = "schedule";

    private String location;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String remark;
    private Integer hardConstraint;
    private Integer remindOffsetMinutes;
  }
}
