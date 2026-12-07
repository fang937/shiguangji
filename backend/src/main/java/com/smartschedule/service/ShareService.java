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
import com.smartschedule.mapper.ScheduleMapper;
import com.smartschedule.mapper.ShareRecordMapper;
import com.smartschedule.vo.ShareLinkVO;
import com.smartschedule.vo.SharedScheduleVO;
import java.time.LocalDateTime;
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
  private final GrantService grantService;
  private final AccessLogService accessLogService;

  public ShareService(
      ShareRecordMapper shareRecordMapper,
      ScheduleMapper scheduleMapper,
      GrantService grantService,
      AccessLogService accessLogService) {
    this.shareRecordMapper = shareRecordMapper;
    this.scheduleMapper = scheduleMapper;
    this.grantService = grantService;
    this.accessLogService = accessLogService;
  }

  public ShareLinkVO create(Long userId, ShareCreateRequest request) {
    Schedule schedule = scheduleMapper.selectById(request.getScheduleId());
    if (schedule == null || !Objects.equals(schedule.getUserId(), userId)) {
      throw new BusinessException("行程不存在");
    }
    ShareRecord record = new ShareRecord();
    record.setUserId(userId);
    record.setScheduleId(schedule.getId());
    record.setShareCode(RandomUtil.randomStringUpper(8));
    record.setLevel(request.getLevel());
    record.setAllowRemark(request.getAllowRemark() == null ? 0 : request.getAllowRemark());
    record.setExpireTime(
        request.getExpireHours() == null || request.getExpireHours() <= 0
            ? null
            : LocalDateTime.now().plusHours(request.getExpireHours()));
    record.setUsedCount(0);
    record.setStatus(Constants.SHARE_ACTIVE);
    shareRecordMapper.insert(record);

    ShareLinkVO vo = new ShareLinkVO();
    vo.setShareCode(record.getShareCode());
    vo.setLink(LINK_PREFIX + record.getShareCode());
    vo.setLevel(record.getLevel());
    vo.setAllowRemark(record.getAllowRemark());
    vo.setExpireTime(record.getExpireTime());
    return vo;
  }

  /** 解析分享内容（受好友两级授权约束） */
  public SharedScheduleVO resolve(Long requesterId, String shareCode) {
    ShareRecord share = findValidShare(shareCode);
    Schedule schedule = scheduleMapper.selectById(share.getScheduleId());
    if (schedule == null) {
      throw new BusinessException("分享的行程不存在");
    }
    GrantRecord grant = grantService.requireGrant(share.getUserId(), requesterId);
    return buildView(share, schedule, grant, requesterId);
  }

  /** 复制为本人独立行程（单向，不产生任何同步关系） */
  @Transactional(rollbackFor = Exception.class)
  public Schedule copy(Long requesterId, String shareCode) {
    ShareRecord share = findValidShare(shareCode);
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
        source.getStartTime() == null ? null : source.getStartTime().minusMinutes(offset));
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

  private ShareRecord findValidShare(String code) {
    String shareCode = extractCode(code);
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

  private String extractCode(String code) {
    if (!StringUtils.hasText(code)) {
      throw new BusinessException("分享码不能为空");
    }
    String trimmed = code.trim();
    int idx = trimmed.lastIndexOf('/');
    return idx >= 0 ? trimmed.substring(idx + 1) : trimmed;
  }
}
