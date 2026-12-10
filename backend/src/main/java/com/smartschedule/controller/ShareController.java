package com.smartschedule.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.smartschedule.common.Result;
import com.smartschedule.dto.CopyShareRequest;
import com.smartschedule.dto.ShareCreateRequest;
import com.smartschedule.dto.ShareSendRequest;
import com.smartschedule.entity.Schedule;
import com.smartschedule.service.ShareService;
import com.smartschedule.vo.ShareLinkVO;
import com.smartschedule.vo.SharedScheduleVO;
import java.util.List;
import javax.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/share")
public class ShareController {

  private final ShareService shareService;

  public ShareController(ShareService shareService) {
    this.shareService = shareService;
  }

  /** 生成分享链接（APP 端完成，Web 后台不参与） */
  @PostMapping
  public Result<ShareLinkVO> create(@Valid @RequestBody ShareCreateRequest request) {
    return Result.ok(shareService.create(StpUtil.getLoginIdAsLong(), request));
  }

  /** 解析分享内容（受两级授权约束），一条链接可包含多条行程 */
  @GetMapping("/{code}")
  public Result<List<SharedScheduleVO>> resolve(@PathVariable String code) {
    return Result.ok(shareService.resolve(StpUtil.getLoginIdAsLong(), code));
  }

  /** 复制为本人独立行程（单向复制，无状态同步） */
  @PostMapping("/copy")
  public Result<Schedule> copy(@Valid @RequestBody CopyShareRequest request) {
    return Result.ok(shareService.copy(StpUtil.getLoginIdAsLong(), request.getShareCode()));
  }

  /** 把分享链接发送给好友 */
  @PostMapping("/send")
  public Result<Void> send(@Valid @RequestBody ShareSendRequest request) {
    shareService.send(StpUtil.getLoginIdAsLong(), request.getShareCode(), request.getFriendId());
    return Result.ok();
  }
}
