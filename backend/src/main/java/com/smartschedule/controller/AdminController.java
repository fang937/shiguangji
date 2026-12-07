package com.smartschedule.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import com.smartschedule.common.PageResult;
import com.smartschedule.common.Result;
import com.smartschedule.entity.AccessLog;
import com.smartschedule.entity.SysConfig;
import com.smartschedule.entity.User;
import com.smartschedule.service.AdminService;
import com.smartschedule.vo.StatsVO;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Web 管理后台接口（仅管理员，只读为主） */
@SaCheckRole("admin")
@RestController
@RequestMapping("/api/admin")
public class AdminController {

  private final AdminService adminService;

  public AdminController(AdminService adminService) {
    this.adminService = adminService;
  }

  @GetMapping("/stats")
  public Result<StatsVO> stats() {
    return Result.ok(adminService.stats());
  }

  @GetMapping("/users")
  public Result<PageResult<User>> users(
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "1") long current,
      @RequestParam(defaultValue = "10") long size) {
    return Result.ok(adminService.pageUsers(keyword, current, size));
  }

  @GetMapping("/logs")
  public Result<PageResult<AccessLog>> logs(
      @RequestParam(defaultValue = "1") long current,
      @RequestParam(defaultValue = "10") long size) {
    return Result.ok(adminService.pageLogs(current, size));
  }

  @GetMapping("/configs")
  public Result<List<SysConfig>> configs() {
    return Result.ok(adminService.listConfigs());
  }

  @PutMapping("/configs/{key}")
  public Result<SysConfig> updateConfig(@PathVariable String key, @RequestParam String value) {
    return Result.ok(adminService.updateConfig(key, value));
  }
}
