package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.Result;
import com.smartschedule.dto.NotificationLogRequest;
import com.smartschedule.entity.AccessLog;
import com.smartschedule.service.NotificationService;
import java.util.List;
import java.util.Map;
import javax.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 通知抓取留痕：跨应用读取上报、自查、一键清空（仅操作本人记录） */
@RestController
@RequestMapping("/api/notification")
public class NotificationController {

  private final NotificationService notificationService;

  public NotificationController(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @PostMapping("/read")
  public Result<AccessLog> read(@Valid @RequestBody NotificationLogRequest request) {
    return Result.ok(notificationService.record(StpUtil.getLoginIdAsLong(), request));
  }

  @GetMapping("/records")
  public Result<List<AccessLog>> records(@RequestParam(required = false) Integer limit) {
    return Result.ok(notificationService.records(StpUtil.getLoginIdAsLong(), limit));
  }

  @DeleteMapping("/records")
  public Result<Map<String, Integer>> clear() {
    int removed = notificationService.clear(StpUtil.getLoginIdAsLong());
    return Result.ok(Map.of("removed", removed));
  }
}
