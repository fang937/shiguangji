package com.smartschedule.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Data;

@Data
public class UserUpdateRequest {

  private String nickname;
  private String avatar;

  /** 免打扰开始，如 23:00 */
  private LocalTime quietStart;

  /** 免打扰结束，如 07:00 */
  private LocalTime quietEnd;

  /** 免打扰模式：daily/single_day/multi_day_continuous/multi_day_daily */
  private String quietMode;

  /** 免打扰开始日期 */
  private LocalDate quietStartDate;

  /** 免打扰结束日期 */
  private LocalDate quietEndDate;

  /** true 表示关闭免打扰（清空免打扰时段） */
  private Boolean clearQuiet;

  /** 当前学期第一周周一日期 */
  private LocalDate semesterStartDate;

  private String pushCid;
}
