package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.PageResult;
import com.smartschedule.common.Result;
import com.smartschedule.dto.PushCidRequest;
import com.smartschedule.dto.PushTestRequest;
import com.smartschedule.entity.PushMessage;
import com.smartschedule.service.PushMessageService;
import com.smartschedule.service.PushService;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.validation.Valid;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 推送中心与消息收件箱接口 */
@RestController
@RequestMapping("/api/push")
public class PushController {

  private final PushMessageService pushMessageService;
  private final PushService pushService;

  public PushController(PushMessageService pushMessageService, PushService pushService) {
    this.pushMessageService = pushMessageService;
    this.pushService = pushService;
  }

  /** 分页查询我的推送消息（支持按分类 share / reminder / social 或具体 type、unreadOnly 筛选） */
  @GetMapping("/messages")
  public Result<PageResult<PushMessage>> messages(
      @RequestParam(required = false) String type,
      @RequestParam(required = false) Boolean unreadOnly,
      @RequestParam(defaultValue = "1") long current,
      @RequestParam(defaultValue = "20") long size) {
    return Result.ok(
        pushMessageService.page(StpUtil.getLoginIdAsLong(), type, unreadOnly, current, size));
  }

  /** 查询未读消息统计（总数与分类角标） */
  @GetMapping("/unread-count")
  public Result<Map<String, Long>> unreadCount() {
    return Result.ok(pushMessageService.unreadCount(StpUtil.getLoginIdAsLong()));
  }

  /** 标记单条消息已读 */
  @PostMapping("/{id}/read")
  public Result<Void> markRead(@PathVariable Long id) {
    pushMessageService.markRead(StpUtil.getLoginIdAsLong(), id);
    return Result.ok();
  }

  /** 全部标记已读（可按分类） */
  @PostMapping("/read-all")
  public Result<Map<String, Integer>> markAllRead(@RequestParam(required = false) String type) {
    int updated = pushMessageService.markAllRead(StpUtil.getLoginIdAsLong(), type);
    return Result.ok(Map.of("updated", updated));
  }

  /** 删除单条消息 */
  @DeleteMapping("/{id}")
  public Result<Void> delete(@PathVariable Long id) {
    pushMessageService.delete(StpUtil.getLoginIdAsLong(), id);
    return Result.ok();
  }

  /** 绑定客户端推送标识（UniPush CID） */
  @PostMapping("/cid")
  public Result<Void> bindCid(@Valid @RequestBody PushCidRequest request) {
    pushMessageService.bindPushCid(StpUtil.getLoginIdAsLong(), request.getPushCid());
    return Result.ok();
  }

  /** 查询推送通道状态 */
  @GetMapping("/status")
  public Result<Map<String, Object>> status() {
    return Result.ok(pushMessageService.status(StpUtil.getLoginIdAsLong()));
  }

  /** 向当前用户发送一条测试推送，用于验证 WebSocket / 站内通知 / 系统通知链路 */
  @PostMapping("/test")
  public Result<PushMessage> test(@RequestBody(required = false) PushTestRequest request) {
    Long userId = StpUtil.getLoginIdAsLong();
    String title =
        request != null && StringUtils.hasText(request.getTitle())
            ? request.getTitle().trim()
            : "拾光集推送测试";
    String content =
        request != null && StringUtils.hasText(request.getContent())
            ? request.getContent().trim()
            : "实时消息通道正常，日程提醒与好友分享将第一时间送达";
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("title", title);
    data.put("message", content);
    PushMessage saved = pushService.push(userId, "system", data);
    return Result.ok(saved);
  }
}
