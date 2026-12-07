package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.Result;
import com.smartschedule.dto.GrantRequest;
import com.smartschedule.entity.GrantRecord;
import com.smartschedule.service.GrantService;
import com.smartschedule.vo.BusySlotVO;
import com.smartschedule.vo.SharedScheduleVO;
import java.time.LocalDate;
import java.util.List;
import javax.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/grant")
public class GrantController {

  private final GrantService grantService;

  public GrantController(GrantService grantService) {
    this.grantService = grantService;
  }

  @PostMapping
  public Result<GrantRecord> grant(@Valid @RequestBody GrantRequest request) {
    return Result.ok(grantService.grant(StpUtil.getLoginIdAsLong(), request));
  }

  @DeleteMapping("/{id}")
  public Result<Void> revoke(@PathVariable Long id) {
    grantService.revoke(StpUtil.getLoginIdAsLong(), id);
    return Result.ok();
  }

  @GetMapping("/outgoing")
  public Result<List<GrantRecord>> outgoing() {
    return Result.ok(grantService.outgoing(StpUtil.getLoginIdAsLong()));
  }

  @GetMapping("/incoming")
  public Result<List<GrantRecord>> incoming() {
    return Result.ok(grantService.incoming(StpUtil.getLoginIdAsLong()));
  }

  /** 忙闲掩码视图（授权1即可，授权2附带标题地点） */
  @GetMapping("/busy/{userId}")
  public Result<List<BusySlotVO>> busy(
      @PathVariable Long userId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return Result.ok(grantService.busySlots(StpUtil.getLoginIdAsLong(), userId, date));
  }

  /** 完整行程视图（需授权2） */
  @GetMapping("/schedules/{userId}")
  public Result<List<SharedScheduleVO>> schedules(
      @PathVariable Long userId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return Result.ok(grantService.detailSchedules(StpUtil.getLoginIdAsLong(), userId, date));
  }
}
