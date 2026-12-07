package com.smartschedule.vo;

import com.smartschedule.entity.User;
import lombok.Data;

@Data
public class LoginVO {

  private String token;
  private String tokenName;
  private User user;

  public LoginVO(String token, String tokenName, User user) {
    this.token = token;
    this.tokenName = tokenName;
    this.user = user;
  }
}
