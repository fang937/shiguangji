package com.smartschedule.dto;

import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.NotEmpty;
import lombok.Data;

/** 手机通讯录匹配好友请求 */
@Data
public class ContactMatchRequest {

  @Valid
  @NotEmpty(message = "联系人列表不能为空")
  private List<ContactItem> contacts;

  @Data
  public static class ContactItem {

    /** 通讯录备注姓名 */
    private String name;

    /** 手机号（允许包含空格、横杠、+86 等格式） */
    private String phone;
  }
}
