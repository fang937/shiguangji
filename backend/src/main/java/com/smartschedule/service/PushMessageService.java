package com.smartschedule.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.PageResult;
import com.smartschedule.dto.PushCidRequest;
import com.smartschedule.entity.PushMessage;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.PushMessageMapper;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.websocket.NotificationWebSocketHandler;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 站内消息与多厂商推送中心服务 */
@Service
public class PushMessageService {

  private static final String DEVICE_KEY_PREFIX = "push:device:";

  private final PushMessageMapper pushMessageMapper;
  private final UserMapper userMapper;
  private final NotificationWebSocketHandler webSocketHandler;
  private final UniPushClient uniPushClient;
  private final StringRedisTemplate redisTemplate;
  private final ObjectMapper objectMapper;

  public PushMessageService(
      PushMessageMapper pushMessageMapper,
      UserMapper userMapper,
      NotificationWebSocketHandler webSocketHandler,
      UniPushClient uniPushClient,
      StringRedisTemplate redisTemplate,
      ObjectMapper objectMapper) {
    this.pushMessageMapper = pushMessageMapper;
    this.userMapper = userMapper;
    this.webSocketHandler = webSocketHandler;
    this.uniPushClient = uniPushClient;
    this.redisTemplate = redisTemplate;
    this.objectMapper = objectMapper;
  }

  public PageResult<PushMessage> page(
      Long userId, String type, Boolean unreadOnly, long current, long size) {
    LambdaQueryWrapper<PushMessage> wrapper =
        Wrappers.<PushMessage>lambdaQuery()
            .eq(PushMessage::getUserId, userId)
            .eq(Boolean.TRUE.equals(unreadOnly), PushMessage::getIsRead, 0);

    if (StringUtils.hasText(type)) {
      switch (type.trim()) {
        case "share" -> wrapper.eq(PushMessage::getType, "share_link");
        case "reminder" -> wrapper.in(PushMessage::getType, List.of("reminder", "schedule_replan"));
        case "social" ->
            wrapper.in(
                PushMessage::getType,
                List.of(
                    "friend_request",
                    "friend_accepted",
                    "friend_rejected",
                    "grant_changed",
                    "grant_revoked"));
        default -> wrapper.eq(PushMessage::getType, type.trim());
      }
    }
    wrapper.orderByDesc(PushMessage::getId);
    Page<PushMessage> page =
        pushMessageMapper.selectPage(new Page<>(current, Math.min(size, 50)), wrapper);
    return PageResult.of(page);
  }

  public Map<String, Long> unreadCount(Long userId) {
    List<PushMessage> unread =
        pushMessageMapper.selectList(
            Wrappers.<PushMessage>lambdaQuery()
                .select(PushMessage::getId, PushMessage::getType)
                .eq(PushMessage::getUserId, userId)
                .eq(PushMessage::getIsRead, 0));
    long share = 0;
    long reminder = 0;
    long social = 0;
    for (PushMessage msg : unread) {
      String t = msg.getType();
      if ("share_link".equals(t)) {
        share++;
      } else if ("reminder".equals(t) || "schedule_replan".equals(t)) {
        reminder++;
      } else if (t != null && (t.startsWith("friend_") || t.startsWith("grant_"))) {
        social++;
      }
    }
    Map<String, Long> counts = new LinkedHashMap<>();
    counts.put("total", (long) unread.size());
    counts.put("shareLink", share);
    counts.put("reminder", reminder);
    counts.put("social", social);
    return counts;
  }

  public void markRead(Long userId, Long id) {
    PushMessage msg = pushMessageMapper.selectById(id);
    if (msg == null || !Objects.equals(msg.getUserId(), userId)) {
      throw new BusinessException("消息不存在");
    }
    if (!Objects.equals(msg.getIsRead(), 1)) {
      msg.setIsRead(1);
      msg.setReadTime(LocalDateTime.now());
      pushMessageMapper.updateById(msg);
    }
  }

  public int markAllRead(Long userId, String type) {
    var update =
        Wrappers.<PushMessage>lambdaUpdate()
            .eq(PushMessage::getUserId, userId)
            .eq(PushMessage::getIsRead, 0)
            .set(PushMessage::getIsRead, 1)
            .set(PushMessage::getReadTime, LocalDateTime.now());
    if (StringUtils.hasText(type)) {
      if ("share".equals(type)) {
        update.eq(PushMessage::getType, "share_link");
      } else if ("reminder".equals(type)) {
        update.in(PushMessage::getType, List.of("reminder", "schedule_replan"));
      } else if ("social".equals(type)) {
        update.in(
            PushMessage::getType,
            List.of(
                "friend_request",
                "friend_accepted",
                "friend_rejected",
                "grant_changed",
                "grant_revoked"));
      } else {
        update.eq(PushMessage::getType, type);
      }
    }
    return pushMessageMapper.update(null, update);
  }

  public void delete(Long userId, Long id) {
    PushMessage msg = pushMessageMapper.selectById(id);
    if (msg == null || !Objects.equals(msg.getUserId(), userId)) {
      throw new BusinessException("消息不存在");
    }
    pushMessageMapper.deleteById(id);
  }

  public void bindPushCid(Long userId, PushCidRequest request) {
    userMapper.update(
        null,
        Wrappers.<User>lambdaUpdate()
            .eq(User::getId, userId)
            .set(User::getPushCid, request.getPushCid().trim()));
    if (StringUtils.hasText(request.getBrand())
        || StringUtils.hasText(request.getManufacturer())
        || StringUtils.hasText(request.getModel())) {
      Map<String, String> meta = new LinkedHashMap<>();
      if (StringUtils.hasText(request.getBrand())) meta.put("brand", request.getBrand().trim());
      if (StringUtils.hasText(request.getManufacturer())) {
        meta.put("manufacturer", request.getManufacturer().trim());
      }
      if (StringUtils.hasText(request.getModel())) meta.put("model", request.getModel().trim());
      if (StringUtils.hasText(request.getOsVersion())) {
        meta.put("osVersion", request.getOsVersion().trim());
      }
      meta.put("updatedAt", LocalDateTime.now().toString());
      try {
        redisTemplate
            .opsForValue()
            .set(
                DEVICE_KEY_PREFIX + userId,
                objectMapper.writeValueAsString(meta),
                Duration.ofDays(30));
      } catch (Exception ignored) {
        // Redis 缓存设备品牌信息失败不影响主流程
      }
    }
  }

  public Map<String, Object> status(Long userId) {
    User user = userMapper.selectById(userId);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("wsOnline", webSocketHandler.isOnline(userId));
    result.put("uniPushEnabled", uniPushClient.isEnabled());
    result.put("pushCidBound", user != null && StringUtils.hasText(user.getPushCid()));
    result.put("unread", unreadCount(userId));
    result.put("channel", uniPushClient.channelInfo());
    result.put("device", readDeviceMeta(userId));
    return result;
  }

  private Map<String, String> readDeviceMeta(Long userId) {
    try {
      String raw = redisTemplate.opsForValue().get(DEVICE_KEY_PREFIX + userId);
      if (StringUtils.hasText(raw)) {
        return objectMapper.readValue(raw, new TypeReference<>() {});
      }
    } catch (Exception ignored) {
      // ignore
    }
    return Map.of();
  }
}
