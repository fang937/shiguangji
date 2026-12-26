package com.smartschedule.controller;

import com.smartschedule.common.Result;
import com.smartschedule.dto.LoginRequest;
import com.smartschedule.dto.PasswordLoginRequest;
import com.smartschedule.dto.SendCodeRequest;
import com.smartschedule.service.AuthService;
import com.smartschedule.vo.LoginVO;
import java.util.HashMap;
import java.util.Map;
import javax.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 手机号验证码登录（单端 APP，无需第三方登录） */
@Validated
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @PostMapping("/send-code")
  public Result<Map<String, Object>> sendCode(@Valid @RequestBody SendCodeRequest request) {
    String devCode = authService.sendCode(request.getPhone());
    Map<String, Object> data = new HashMap<>();
    data.put("sent", true);
    if (devCode != null) {
      // 演示模式返回验证码，方便联调
      data.put("devCode", devCode);
    }
    return Result.ok(data);
  }

  @PostMapping("/login")
  public Result<LoginVO> login(@Valid @RequestBody LoginRequest request) {
    return Result.ok(authService.login(request));
  }

  /** 手机号 + 密码登录（配合记住密码与自动登录） */
  @PostMapping("/login-password")
  public Result<LoginVO> loginByPassword(@Valid @RequestBody PasswordLoginRequest request) {
    return Result.ok(authService.loginByPassword(request));
  }
}
