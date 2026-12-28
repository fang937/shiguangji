package com.smartschedule.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.PageResult;
import com.smartschedule.common.Result;
import com.smartschedule.entity.AccessLog;
import com.smartschedule.entity.SysConfig;
import com.smartschedule.entity.User;
import com.smartschedule.service.AdminService;
import com.smartschedule.service.RuntimeConfigService;
import com.smartschedule.vo.StatsVO;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Web 管理后台接口（看板/用户/日志/写入仅管理员；配置读取按角色隐藏敏感密钥） */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

  private final AdminService adminService;
  private final RuntimeConfigService runtimeConfigService;

  public AdminController(AdminService adminService, RuntimeConfigService runtimeConfigService) {
    this.adminService = adminService;
    this.runtimeConfigService = runtimeConfigService;
  }

  @SaCheckRole("admin")
  @GetMapping("/stats")
  public Result<StatsVO> stats() {
    return Result.ok(adminService.stats());
  }

  @SaCheckRole("admin")
  @GetMapping("/users")
  public Result<PageResult<User>> users(
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "1") long current,
      @RequestParam(defaultValue = "10") long size) {
    return Result.ok(adminService.pageUsers(keyword, current, size));
  }

  @SaCheckRole("admin")
  @GetMapping("/logs")
  public Result<PageResult<AccessLog>> logs(
      @RequestParam(defaultValue = "1") long current,
      @RequestParam(defaultValue = "10") long size) {
    return Result.ok(adminService.pageLogs(current, size));
  }

  /** 读取运营配置：管理员看到掩码后的全部项，非管理员仅看到非敏感公开配置 */
  @GetMapping("/configs")
  public Result<List<SysConfig>> configs() {
    return Result.ok(adminService.listConfigs(StpUtil.hasRole("admin")));
  }

  /** 读取运行时 AI / ASR / PP-OCR 配置快照：管理员看到掩码，非管理员剔除所有敏感密钥项 */
  @GetMapping("/configs/runtime")
  public Result<Map<String, Object>> runtimeConfigs() {
    return Result.ok(runtimeConfigService.snapshot(StpUtil.hasRole("admin")));
  }

  /** 管理员写入运行时 API Key / 接口地址 / 模型（立即生效并持久化至 sys_config） */
  @SaCheckRole("admin")
  @PutMapping("/configs/secrets")
  public Result<Map<String, Object>> updateRuntimeSecret(@RequestBody Map<String, String> body) {
    return Result.ok(
        runtimeConfigService.updateTarget(
            body == null ? null : body.get("target"), body == null ? null : body.get("value")));
  }

  @SaCheckRole("admin")
  @PutMapping("/configs/{key}")
  public Result<SysConfig> updateConfig(@PathVariable String key, @RequestParam String value) {
    return Result.ok(adminService.updateConfig(key, value));
  }
}
