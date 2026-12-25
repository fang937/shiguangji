package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Constants;
import com.smartschedule.common.ResultCode;
import com.smartschedule.dto.GrantRequest;
import com.smartschedule.entity.GrantRecord;
import com.smartschedule.entity.Schedule;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.GrantRecordMapper;
import com.smartschedule.mapper.ScheduleMapper;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.vo.BusySlotVO;
import com.smartschedule.vo.SharedScheduleVO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 两级好友授权 + 临时共享：授权1仅忙闲掩码，授权2完整行程，敏感备注需二次授权 */
@Service
public class GrantService {

  private final GrantRecordMapper grantRecordMapper;
  private final ScheduleMapper scheduleMapper;
  private final UserMapper userMapper;
  private final FriendService friendService;
  private final AccessLogService accessLogService;
  private final PushService pushService;

  public GrantService(
      GrantRecordMapper grantRecordMapper,
      ScheduleMapper scheduleMapper,
      UserMapper userMapper,
      FriendService friendService,
      AccessLogService accessLogService,
      PushService pushService) {
    this.grantRecordMapper = grantRecordMapper;
    this.scheduleMapper = scheduleMapper;
    this.userMapper = userMapper;
    this.friendService = friendService;
    this.accessLogService = accessLogService;
    this.pushService = pushService;
  }

  /** 授权 / 临时共享（durationHours 为空表示长期） */
  @Transactional(rollbackFor = Exception.class)
  public GrantRecord grant(Long grantorId, GrantRequest request) {
    if (Objects.equals(grantorId, request.getGranteeId())) {
      throw new BusinessException("不能给自己授权");
    }
    friendService.requireFriend(grantorId, request.getGranteeId());

    GrantRecord record =
        grantRecordMapper.selectOne(
            Wrappers.<GrantRecord>lambdaQuery()
                .eq(GrantRecord::getGrantorId, grantorId)
                .eq(GrantRecord::getGranteeId, request.getGranteeId())
                .orderByDesc(GrantRecord::getId)
                .last("limit 1"));
    if (record == null) {
      record = new GrantRecord();
      record.setGrantorId(grantorId);
      record.setGranteeId(request.getGranteeId());
    }
    record.setLevel(request.getLevel());
    // 敏感备注属于授权 2 的二次授权，仅授权 1 时不允许开放备注
    record.setAllowRemark(
        request.getLevel() != null
                && request.getLevel() >= Constants.GRANT_LEVEL_FULL
                && Objects.equals(request.getAllowRemark(), 1)
            ? 1
            : 0);
    record.setExpireTime(
        request.getDurationHours() == null || request.getDurationHours() <= 0
            ? null
            : LocalDateTime.now().plusHours(request.getDurationHours()));
    record.setStatus(Constants.GRANT_ACTIVE);
    if (record.getId() == null) {
      grantRecordMapper.insert(record);
    } else {
      grantRecordMapper.updateById(record);
    }

    User grantor = userMapper.selectById(grantorId);
    String grantorName =
        grantor != null && StringUtils.hasText(grantor.getNickname())
            ? grantor.getNickname()
            : "用户" + grantorId;
    String levelText =
        record.getLevel() != null && record.getLevel() >= Constants.GRANT_LEVEL_FULL
            ? "完整行程（授权 2）"
            : "忙闲掩码（授权 1）";
    pushService.push(
        request.getGranteeId(),
        "grant_changed",
        Map.of(
            "grantorId",
            grantorId,
            "grantorNickname",
            grantorName,
            "level",
            record.getLevel(),
            "message",
            "好友「" + grantorName + "」已向你开放" + levelText));
    return record;
  }

  public void revoke(Long grantorId, Long id) {
    GrantRecord record = grantRecordMapper.selectById(id);
    if (record == null || !Objects.equals(record.getGrantorId(), grantorId)) {
      throw new BusinessException("授权记录不存在");
    }
    record.setStatus(Constants.GRANT_REVOKED);
    grantRecordMapper.updateById(record);
    User grantor = userMapper.selectById(grantorId);
    String grantorName =
        grantor != null && StringUtils.hasText(grantor.getNickname())
            ? grantor.getNickname()
            : "用户" + grantorId;
    pushService.push(
        record.getGranteeId(),
        "grant_revoked",
        Map.of(
            "grantorId",
            grantorId,
            "grantorNickname",
            grantorName,
            "message",
            "好友「" + grantorName + "」已撤回行程查看授权"));
  }

  public List<GrantRecord> outgoing(Long grantorId) {
    return grantRecordMapper.selectList(
        Wrappers.<GrantRecord>lambdaQuery()
            .eq(GrantRecord::getGrantorId, grantorId)
            .orderByDesc(GrantRecord::getId));
  }

  public List<GrantRecord> incoming(Long granteeId) {
    return grantRecordMapper.selectList(
        Wrappers.<GrantRecord>lambdaQuery()
            .eq(GrantRecord::getGranteeId, granteeId)
            .orderByDesc(GrantRecord::getId));
  }

  /** 获取当前有效授权，过期自动回收 */
  public GrantRecord effectiveGrant(Long grantorId, Long granteeId) {
    GrantRecord record =
        grantRecordMapper.selectOne(
            Wrappers.<GrantRecord>lambdaQuery()
                .eq(GrantRecord::getGrantorId, grantorId)
                .eq(GrantRecord::getGranteeId, granteeId)
                .eq(GrantRecord::getStatus, Constants.GRANT_ACTIVE)
                .orderByDesc(GrantRecord::getId)
                .last("limit 1"));
    if (record == null) {
      return null;
    }
    if (record.getExpireTime() != null && record.getExpireTime().isBefore(LocalDateTime.now())) {
      record.setStatus(Constants.GRANT_EXPIRED);
      grantRecordMapper.updateById(record);
      return null;
    }
    return record;
  }

  /** 忙闲掩码视图（授权1即可） */
  public List<BusySlotVO> busySlots(Long requesterId, Long grantorId, LocalDate date) {
    GrantRecord grant = requireGrant(grantorId, requesterId);
    accessLogService.record(grantorId, requesterId, "read_busy", "schedule", null, date.toString());

    boolean full = grant.getLevel() != null && grant.getLevel() >= Constants.GRANT_LEVEL_FULL;
    boolean remarkVisible = full && Objects.equals(grant.getAllowRemark(), 1);
    List<BusySlotVO> result = new ArrayList<>();
    for (Schedule schedule : listSchedulesOfDay(grantorId, date)) {
      BusySlotVO vo = new BusySlotVO();
      vo.setStartTime(schedule.getStartTime());
      vo.setEndTime(schedule.getEndTime());
      vo.setBusy(true);
      vo.setMasked(!full);
      if (full) {
        vo.setTitle(schedule.getTitle());
        vo.setLocation(schedule.getLocation());
        if (remarkVisible) {
          vo.setRemark(schedule.getRemark());
        }
      }
      result.add(vo);
    }
    if (remarkVisible) {
      accessLogService.record(
          grantorId, requesterId, "read_remark", "schedule", null, date.toString());
    }
    return result;
  }

  /** 完整行程视图（需授权2） */
  public List<SharedScheduleVO> detailSchedules(Long requesterId, Long grantorId, LocalDate date) {
    GrantRecord grant = requireGrant(grantorId, requesterId);
    if (grant.getLevel() == null || grant.getLevel() < Constants.GRANT_LEVEL_FULL) {
      throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "对方仅开放忙闲时间，无法查看行程详情");
    }
    boolean remarkVisible = Objects.equals(grant.getAllowRemark(), 1);
    accessLogService.record(
        grantorId, requesterId, "read_detail", "schedule", null, date.toString());

    List<SharedScheduleVO> result = new ArrayList<>();
    for (Schedule schedule : listSchedulesOfDay(grantorId, date)) {
      SharedScheduleVO vo = new SharedScheduleVO();
      vo.setScheduleId(schedule.getId());
      vo.setTitle(schedule.getTitle());
      vo.setLocation(schedule.getLocation());
      vo.setStartTime(schedule.getStartTime());
      vo.setEndTime(schedule.getEndTime());
      vo.setLevel(grant.getLevel());
      vo.setMasked(false);
      if (remarkVisible) {
        vo.setRemark(schedule.getRemark());
      }
      result.add(vo);
    }
    if (remarkVisible) {
      accessLogService.record(
          grantorId, requesterId, "read_remark", "schedule", null, date.toString());
    }
    return result;
  }

  public GrantRecord requireGrant(Long grantorId, Long granteeId) {
    GrantRecord grant = effectiveGrant(grantorId, granteeId);
    if (grant == null) {
      throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "对方未向你开放行程权限");
    }
    return grant;
  }

  private List<Schedule> listSchedulesOfDay(Long userId, LocalDate date) {
    return scheduleMapper.selectList(
        Wrappers.<Schedule>lambdaQuery()
            .eq(Schedule::getUserId, userId)
            .ne(Schedule::getStatus, Constants.SCHEDULE_CANCELED)
            .ge(Schedule::getStartTime, date.atStartOfDay())
            .lt(Schedule::getStartTime, date.plusDays(1).atStartOfDay())
            .orderByAsc(Schedule::getStartTime));
  }
}
