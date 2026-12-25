package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Result;
import com.smartschedule.dto.ContactMatchRequest;
import com.smartschedule.entity.Friendship;
import com.smartschedule.service.FriendService;
import com.smartschedule.vo.ContactMatchVO;
import com.smartschedule.vo.FriendVO;
import java.util.List;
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

@RestController
@RequestMapping("/api/friend")
public class FriendController {

  private final FriendService friendService;

  public FriendController(FriendService friendService) {
    this.friendService = friendService;
  }

  /** 发送好友申请：支持通过好友 ID 或 11 位手机号添加 */
  @PostMapping("/request")
  public Result<Friendship> request(
      @RequestParam(required = false) Long friendId,
      @RequestParam(required = false) String phone) {
    Long userId = StpUtil.getLoginIdAsLong();
    if (friendId != null) {
      return Result.ok(friendService.request(userId, friendId));
    }
    if (StringUtils.hasText(phone)) {
      return Result.ok(friendService.requestByPhone(userId, phone));
    }
    throw new BusinessException("请输入好友 ID 或手机号");
  }

  /** 手机通讯录批量匹配已注册好友 */
  @PostMapping("/contacts/match")
  public Result<List<ContactMatchVO>> matchContacts(
      @Valid @RequestBody ContactMatchRequest request) {
    return Result.ok(
        friendService.matchContacts(StpUtil.getLoginIdAsLong(), request.getContacts()));
  }

  /** 搜索用户（支持 ID / 手机号 / 昵称） */
  @GetMapping("/search")
  public Result<List<ContactMatchVO>> search(@RequestParam String keyword) {
    return Result.ok(friendService.searchUsers(StpUtil.getLoginIdAsLong(), keyword));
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
