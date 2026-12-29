package com.smartschedule.service;

import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Constants;
import com.smartschedule.common.ResultCode;
import com.smartschedule.dto.ShareCreateRequest;
import com.smartschedule.entity.GrantRecord;
import com.smartschedule.entity.Schedule;
import com.smartschedule.entity.ShareRecord;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.ScheduleMapper;
import com.smartschedule.mapper.ShareRecordMapper;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.vo.ShareLinkVO;
import com.smartschedule.vo.SharedScheduleVO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 行程链接单向复制： 链接的生成、解析、写入均在 APP 端发起；内容严格遵循两级授权，不构成多人协同或状态同步。 */
@Service
public class ShareService {

  private static final String LINK_PREFIX = "smartschedule://share/";

  private final ShareRecordMapper shareRecordMapper;
  private final ScheduleMapper scheduleMapper;
  private final UserMapper userMapper;
  private final GrantService grantService;
  private final FriendService friendService;
  private final AccessLogService accessLogService;
  private final PushService pushService;

  public ShareService(
      ShareRecordMapper shareRecordMapper,
      ScheduleMapper scheduleMapper,
      UserMapper userMapper,
      GrantService grantService,
      FriendService friendService,
      AccessLogService accessLogService,
      PushService pushService) {
    this.shareRecordMapper = shareRecordMapper;
    this.scheduleMapper = scheduleMapper;
    this.userMapper = userMapper;
    this.grantService = grantService;
    this.friendService = friendService;
    this.accessLogService = accessLogService;
    this.pushService = pushService;
  }

  /** 生成分享链接：支持一次分享多条行程，每条行程一条分享记录，共用一个链接 */
  public ShareLinkVO create(Long userId, ShareCreateRequest request) {
    List<Long> scheduleIds = new ArrayList<>();
    if (request.getScheduleIds() != null && !request.getScheduleIds().isEmpty()) {
      scheduleIds.addAll(request.getScheduleIds());
    } else if (request.getScheduleId() != null) {
      scheduleIds.add(request.getScheduleId());
    }
    if (scheduleIds.isEmpty()) {
      throw new BusinessException("请选择要分享的行程");
    }

    LocalDateTime expireTime =
        request.getExpireHours() == null || request.getExpireHours() <= 0
            ? null
            : LocalDateTime.now().plusHours(request.getExpireHours());
    List<String> codes = new ArrayList<>();
    for (Long scheduleId : scheduleIds) {
      Schedule schedule = scheduleMapper.selectById(scheduleId);
      if (schedule == null || !Objects.equals(schedule.getUserId(), userId)) {
        throw new BusinessException("行程不存在");
      }
      ShareRecord record = new ShareRecord();
      record.setUserId(userId);
      record.setScheduleId(schedule.getId());
      record.setShareCode(RandomUtil.randomStringUpper(8));
      record.setLevel(request.getLevel());
      record.setAllowRemark(request.getAllowRemark() == null ? 0 : request.getAllowRemark());
      record.setExpireTime(expireTime);
      record.setUsedCount(0);
      record.setStatus(Constants.SHARE_ACTIVE);
      shareRecordMapper.insert(record);
      codes.add(record.getShareCode());
    }

    ShareLinkVO vo = new ShareLinkVO();
    vo.setShareCode(codes.get(0));
    vo.setShareCodes(codes);
    vo.setCount(codes.size());
    vo.setLink(LINK_PREFIX + String.join(",", codes));
    vo.setLevel(request.getLevel());
    vo.setAllowRemark(request.getAllowRemark() == null ? 0 : request.getAllowRemark());
    vo.setExpireTime(expireTime);
    return vo;
  }

  /** 解析分享内容（受好友两级授权约束），一条链接可包含多条行程 */
  public List<SharedScheduleVO> resolve(Long requesterId, String code) {
    List<String> codes = splitCodes(code);
    if (codes.isEmpty()) {
      throw new BusinessException("分享码不能为空");
    }
    SharedScheduleVO demo = sample(codes);
    if (demo != null) return List.of(demo);
    List<SharedScheduleVO> result = new ArrayList<>();
    for (String shareCode : codes) {
      ShareRecord share = findValidShare(shareCode);
      Schedule schedule = scheduleMapper.selectById(share.getScheduleId());
      if (schedule == null) {
        throw new BusinessException("分享的行程不存在");
      }
      GrantRecord grant = grantService.requireGrant(share.getUserId(), requesterId);
      SharedScheduleVO view = buildView(share, schedule, grant, requesterId);
      view.setShareCode(share.getShareCode());
      result.add(view);
    }
    return result;
  }

  /** 复制为本人独立行程（单向，不产生任何同步关系）；一条链接含多条行程时复制第一条 */
  @Transactional(rollbackFor = Exception.class)
  public Schedule copy(Long requesterId, String shareCode) {
    List<String> codes = splitCodes(shareCode);
    if (codes.isEmpty()) {
      throw new BusinessException("分享码不能为空");
    }
    SharedScheduleVO demo = sample(codes);
    if (demo != null) return copySample(requesterId, demo);
    ShareRecord share = findValidShare(codes.get(0));
    if (Objects.equals(share.getUserId(), requesterId)) {
      throw new BusinessException("不能复制自己分享的行程");
    }
    Schedule source = scheduleMapper.selectById(share.getScheduleId());
    if (source == null) {
      throw new BusinessException("分享的行程不存在");
    }
    GrantRecord grant = grantService.requireGrant(share.getUserId(), requesterId);
    SharedScheduleVO view = buildView(share, source, grant, requesterId);
    boolean full = view.getLevel() != null && view.getLevel() >= Constants.GRANT_LEVEL_FULL;

    Schedule copy = new Schedule();
    copy.setUserId(requesterId);
    copy.setTitle(full ? source.getTitle() : "忙碌");
    copy.setLocation(full ? source.getLocation() : null);
    copy.setLongitude(full ? source.getLongitude() : null);
    copy.setLatitude(full ? source.getLatitude() : null);
    copy.setStartTime(source.getStartTime());
    copy.setEndTime(source.getEndTime());
    copy.setHardConstraint(0);
    copy.setStatus(Constants.SCHEDULE_PENDING);
    copy.setSource(3);
    // 单向复制不携带对方备注，备注默认仅本机保存
    copy.setRemark(null);
    copy.setRemarkLocalOnly(1);
    int offset = source.getRemindOffsetMinutes() == null ? 15 : source.getRemindOffsetMinutes();
    copy.setRemindOffsetMinutes(offset);
    copy.setRemindTime(
        source.getStartTime() == null || offset <= 0
            ? null
            : source.getStartTime().minusMinutes(offset));
    copy.setReminded(0);
    scheduleMapper.insert(copy);

    share.setUsedCount((share.getUsedCount() == null ? 0 : share.getUsedCount()) + 1);
    shareRecordMapper.updateById(share);

    accessLogService.record(
        share.getUserId(),
        requesterId,
        "copy_schedule",
        "schedule",
        source.getId(),
        "复制行程#" + source.getId());
    return copy;
  }

  /** 把分享链接推送给指定好友（仅好友之间，单向复制语义不变，同步写入好友消息收件箱） */
  public void send(Long userId, String shareCode, Long friendId) {
    List<String> codes = splitCodes(shareCode);
    if (codes.isEmpty()) {
      throw new BusinessException("分享码不能为空");
    }
    List<String> titles = new ArrayList<>();
    boolean anyFull = false;
    for (String code : codes) {
      ShareRecord share = findValidShare(code);
      if (share.getLevel() != null && share.getLevel() >= Constants.GRANT_LEVEL_FULL) {
        anyFull = true;
        Schedule schedule = scheduleMapper.selectById(share.getScheduleId());
        if (schedule != null && StringUtils.hasText(schedule.getTitle())) {
          titles.add(schedule.getTitle());
        }
      }
    }
    friendService.requireFriend(userId, friendId);
    User sender = userMapper.selectById(userId);
    String fromName =
        sender != null && StringUtils.hasText(sender.getNickname())
            ? sender.getNickname()
            : "用户" + userId;
    String fullLink = LINK_PREFIX + String.join(",", codes);
    String preview =
        !anyFull
            ? "（忙闲时段）"
            : titles.isEmpty()
                ? ""
                : "（" + titles.get(0) + (titles.size() > 1 ? " 等" : "") + "）";
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("fromUserId", userId);
    payload.put("fromNickname", fromName);
    payload.put("link", fullLink);
    payload.put("shareCode", String.join(",", codes));
    payload.put("count", codes.size());
    payload.put("previewTitle", titles.isEmpty() ? "" : titles.get(0));
    payload.put(
        "message",
        "好友「" + fromName + "」向你分享了 " + codes.size() + " 条行程" + preview + "，点击查看并一键导入");
    pushService.push(friendId, "share_link", payload);
    accessLogService.record(userId, friendId, "share_send", "share", null, "发送行程链接");
  }

  private SharedScheduleVO buildView(
      ShareRecord share, Schedule schedule, GrantRecord grant, Long requesterId) {
    int level =
        Math.min(
            share.getLevel() == null ? 1 : share.getLevel(),
            grant.getLevel() == null ? 1 : grant.getLevel());
    boolean full = level >= Constants.GRANT_LEVEL_FULL;
    boolean remarkVisible =
        full
            && Objects.equals(share.getAllowRemark(), 1)
            && Objects.equals(grant.getAllowRemark(), 1);

    SharedScheduleVO vo = new SharedScheduleVO();
    vo.setScheduleId(schedule.getId());
    vo.setStartTime(schedule.getStartTime());
    vo.setEndTime(schedule.getEndTime());
    vo.setLevel(level);
    vo.setMasked(!full);
    if (full) {
      vo.setTitle(schedule.getTitle());
      vo.setLocation(schedule.getLocation());
      accessLogService.record(
          share.getUserId(), requesterId, "read_detail", "schedule", schedule.getId(), "查看分享行程");
    } else {
      vo.setTitle("忙碌");
      accessLogService.record(
          share.getUserId(), requesterId, "read_busy", "schedule", schedule.getId(), "查看分享忙闲");
    }
    if (remarkVisible) {
      vo.setRemark(schedule.getRemark());
      accessLogService.record(
          share.getUserId(), requesterId, "read_remark", "schedule", schedule.getId(), "查看分享备注");
    }
    return vo;
  }

  private ShareRecord findValidShare(String shareCode) {
    ShareRecord share =
        shareRecordMapper.selectOne(
            Wrappers.<ShareRecord>lambdaQuery()
                .eq(ShareRecord::getShareCode, shareCode)
                .last("limit 1"));
    if (share == null || !Objects.equals(share.getStatus(), Constants.SHARE_ACTIVE)) {
      throw new BusinessException("分享链接无效或已失效");
    }
    if (share.getExpireTime() != null && share.getExpireTime().isBefore(LocalDateTime.now())) {
      share.setStatus(Constants.SHARE_INVALID);
      shareRecordMapper.updateById(share);
      throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "分享链接已过期");
    }
    return share;
  }

  /** 从链接或分享码中取出全部分享码（多条行程以逗号分隔） */
  // 示例使用独立的保留格式，不引用真实分享记录，也不读取其他用户的行程。
  private SharedScheduleVO sample(List<String> codes) {
    if (codes.size() != 1 || !codes.get(0).matches("demo-[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
      return null;
    }
    LocalDate date;
    try {
      date = LocalDate.parse(codes.get(0).substring(5));
    } catch (DateTimeParseException e) {
      throw new BusinessException("示例日期无效");
    }
    if (date.isAfter(LocalDate.now().plusDays(1)) || date.isBefore(LocalDate.now().minusDays(30))) {
      throw new BusinessException("示例已过期，请重新发送测试推送");
    }
    SharedScheduleVO demo = new SharedScheduleVO();
    demo.setShareCode(codes.get(0));
    demo.setMasked(false);
    demo.setLevel(Constants.GRANT_LEVEL_FULL);
    demo.setTitle("【测试】日程分享体验");
    demo.setStartTime(date.atTime(10, 0));
    demo.setEndTime(date.atTime(10, 30));
    demo.setRemark("示例行程，仅在你确认复制后添加，可随时删除。");
    return demo;
  }

  private Schedule copySample(Long userId, SharedScheduleVO demo) {
    // 对同一用户的并发点击串行查重。示例不产生系统提醒。
    userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getId, userId).last("FOR UPDATE"));
    Schedule existing = scheduleMapper.selectOne(
        Wrappers.<Schedule>lambdaQuery().eq(Schedule::getUserId, userId)
            .eq(Schedule::getSource, 3).eq(Schedule::getTitle, demo.getTitle())
            .eq(Schedule::getStartTime, demo.getStartTime()).last("LIMIT 1"));
    if (existing != null) return existing;
    Schedule copy = new Schedule();
    copy.setUserId(userId);
    copy.setTitle(demo.getTitle());
    copy.setStartTime(demo.getStartTime());
    copy.setEndTime(demo.getEndTime());
    copy.setSource(3);
    copy.setStatus(Constants.SCHEDULE_PENDING);
    copy.setHardConstraint(0);
    copy.setRemarkLocalOnly(1);
    copy.setRemindOffsetMinutes(0);
    copy.setReminded(1);
    scheduleMapper.insert(copy);
    return copy;
  }

  private List<String> splitCodes(String code) {
    List<String> codes = new ArrayList<>();
    if (!StringUtils.hasText(code)) {
      return codes;
    }
    String trimmed = code.trim();
    int idx = trimmed.lastIndexOf('/');
    String raw = idx >= 0 ? trimmed.substring(idx + 1) : trimmed;
    for (String item : raw.split(",")) {
      String value = item.trim();
      if (StringUtils.hasText(value)) {
        codes.add(value);
      }
    }
    return codes;
  }
}
