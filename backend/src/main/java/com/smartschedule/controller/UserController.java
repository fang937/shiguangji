package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.Result;
import com.smartschedule.dto.SetPasswordRequest;
import com.smartschedule.dto.UserUpdateRequest;
import com.smartschedule.entity.User;
import com.smartschedule.service.AuthService;
import com.smartschedule.service.UserService;
import javax.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user")
public class UserController {

  private final UserService userService;
  private final AuthService authService;

  public UserController(UserService userService, AuthService authService) {
    this.userService = userService;
    this.authService = authService;
  }

  @GetMapping("/me")
  public Result<User> me() {
    return Result.ok(userService.getProfile(StpUtil.getLoginIdAsLong()));
  }

  @PutMapping("/me")
  public Result<User> update(@RequestBody UserUpdateRequest request) {
    return Result.ok(userService.updateProfile(StpUtil.getLoginIdAsLong(), request));
  }

  @PostMapping("/password")
  public Result<Void> setPassword(@Valid @RequestBody SetPasswordRequest request) {
    authService.setPassword(StpUtil.getLoginIdAsLong(), request);
    return Result.ok();
  }

  @PostMapping("/logout")
  public Result<Void> logout() {
    userService.logout();
    return Result.ok();
  }
}
