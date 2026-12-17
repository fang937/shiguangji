package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.Result;
import com.smartschedule.entity.Friendship;
import com.smartschedule.service.FriendService;
import com.smartschedule.vo.FriendVO;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/friend")
public class FriendController {

  private final FriendService friendService;

  public FriendController(FriendService friendService) {
    this.friendService = friendService;
  }

  @PostMapping("/request")
  public Result<Friendship> request(@RequestParam Long friendId) {
    return Result.ok(friendService.request(StpUtil.getLoginIdAsLong(), friendId));
  }

  @PostMapping("/{id}/accept")
  public Result<Friendship> accept(@PathVariable Long id) {
    return Result.ok(friendService.accept(StpUtil.getLoginIdAsLong(), id));
  }

  @PostMapping("/{id}/reject")
  public Result<Friendship> reject(@PathVariable Long id) {
    return Result.ok(friendService.reject(StpUtil.getLoginIdAsLong(), id));
  }

  @DeleteMapping("/{id}")
  public Result<Void> delete(@PathVariable Long id) {
    friendService.delete(StpUtil.getLoginIdAsLong(), id);
    return Result.ok();
  }

  @GetMapping("/list")
  public Result<List<FriendVO>> list() {
    return Result.ok(friendService.list(StpUtil.getLoginIdAsLong()));
  }

  @GetMapping("/pending")
  public Result<List<FriendVO>> pending() {
    return Result.ok(friendService.pending(StpUtil.getLoginIdAsLong()));
  }

  /** 我发出的好友申请（含已拒绝） */
  @GetMapping("/sent")
  public Result<List<FriendVO>> sent() {
    return Result.ok(friendService.sent(StpUtil.getLoginIdAsLong()));
  }
}
