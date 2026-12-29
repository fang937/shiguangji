package com.smartschedule.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.entity.PushMessage;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.PushMessageMapper;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.websocket.NotificationWebSocketHandler;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 统一消息推送中心：
 * 1. 先持久化到站内消息表（push_message），离线或切换账号绝不丢消息；
 * 2. 在线会话走 WebSocket 实时推送；
 * 3. 配置 UniPush 2.0 时走厂商通道离线补发。
 */
@Slf4j
@Service
public class PushService {

  private final NotificationWebSocketHandler webSocketHandler;
  private final UniPushClient uniPushClient;
  private final UserMapper userMapper;
  private final PushMessageMapper pushMessageMapper;
  private final ObjectMapper objectMapper;

  public PushService(
      NotificationWebSocketHandler webSocketHandler,
      UniPushClient uniPushClient,
      UserMapper userMapper,
      PushMessageMapper pushMessageMapper,
      ObjectMapper objectMapper) {
    this.webSocketHandler = webSocketHandler;
    this.uniPushClient = uniPushClient;
    this.userMapper = userMapper;
    this.pushMessageMapper = pushMessageMapper;
    this.objectMapper = objectMapper;
  }

  public PushMessage push(Long userId, String type, Object data) {
    return push(userId, type, data, null);
  }

  /** Write related business state after inbox persistence, before notifying online clients. */
  PushMessage push(Long userId, String type, Object data, Runnable afterSave) {
    String title = resolveTitle(type, data);
    String body = resolveBody(type, data);
    Long senderId = extractSenderId(data);

    PushMessage record = new PushMessage();
    record.setUserId(userId);
    record.setSenderId(senderId);
    record.setType(type);
    record.setTitle(title);
    record.setContent(body);
    record.setPayload(serialize(data));
    record.setIsRead(0);
    record.setPushChannel("inbox");
    try {
      pushMessageMapper.insert(record);
    } catch (Exception e) {
      log.warn("站内消息入库失败 userId={}, type={}: {}", userId, type, e.getMessage());
    }

    if (afterSave != null && record.getId() != null) {
      afterSave.run();
    }

    Map<String, Object> message = new LinkedHashMap<>();
    message.put("messageId", record.getId());
    message.put("type", type);
    message.put("title", title);
    message.put("content", body);
    message.put("data", data);
    message.put("time", LocalDateTime.now().toString());

    List<String> channels = new ArrayList<>();
    channels.add("inbox");

    if (webSocketHandler.sendToUser(userId, message)) {
      channels.add("ws");
    }

    // 用户离线 / 未打开 APP 时通过 UniPush 厂商通道补发
    if (uniPushClient.isEnabled()) {
      User user = userMapper.selectById(userId);
      if (user != null
          && StringUtils.hasText(user.getPushCid())
          && uniPushClient.pushToCid(user.getPushCid(), title, body, message)) {
        channels.add("unipush");
      }
    }

    if (record.getId() != null && channels.size() > 1) {
      record.setPushChannel(String.join(",", channels));
      try {
        pushMessageMapper.updateById(record);
      } catch (Exception ignored) {
        // 忽略渠道标记更新失败
      }
    }
    log.info("推送消息 userId={}, type={}, channels={}", userId, type, channels);
    return record;
  }

  private String serialize(Object data) {
    if (data == null) {
      return null;
    }
    try {
      return objectMapper.writeValueAsString(data);
    } catch (Exception e) {
      return String.valueOf(data);
    }
  }

  @SuppressWarnings("unchecked")
  private Long extractSenderId(Object data) {
    if (!(data instanceof Map<?, ?> raw)) {
      return null;
    }
    Map<String, Object> map = (Map<String, Object>) raw;
    for (String key : List.of("fromUserId", "grantorId", "friendId", "senderId")) {
      Object value = map.get(key);
      if (value instanceof Number num) {
        return num.longValue();
      }
      if (value instanceof String str && StringUtils.hasText(str)) {
        try {
          return Long.parseLong(str.trim());
        } catch (NumberFormatException ignored) {
          // ignore
        }
      }
    }
    return null;
  }

  @SuppressWarnings("unchecked")
  private String resolveTitle(String type, Object data) {
    if (data instanceof Map<?, ?> raw
        && ("system".equals(type) || Boolean.TRUE.equals(raw.get("test")))) {
      Object custom = ((Map<String, Object>) raw).get("title");
      if (custom != null && StringUtils.hasText(String.valueOf(custom))) {
        return String.valueOf(custom);
      }
    }
    if ("reminder".equals(type) && data instanceof Map<?, ?> raw) {
      Object stageText = ((Map<String, Object>) raw).get("stageText");
      if (stageText != null && StringUtils.hasText(String.valueOf(stageText))) {
        return "行程" + stageText;
      }
    }
    return switch (type) {
      case "reminder" -> "行程提醒";
      case "grant_changed" -> "行程授权变更";
      case "grant_revoked" -> "行程授权已撤回";
      case "friend_request" -> "新的好友申请";
      case "friend_accepted" -> "好友申请已通过";
      case "friend_rejected" -> "好友申请未通过";
      case "share_link" -> "收到好友分享的行程";
      case "schedule_replan" -> "行程超时重排建议";
      case "system" -> "系统通知";
      default -> "拾光集通知";
    };
  }

  @SuppressWarnings("unchecked")
  private String resolveBody(String type, Object data) {
    if (data instanceof Map<?, ?> raw) {
      Map<String, Object> map = (Map<String, Object>) raw;
      Object message = map.get("message");
      if (message != null && StringUtils.hasText(String.valueOf(message))) {
        return String.valueOf(message);
      }
      if ("share_link".equals(type)) {
        Object count = map.getOrDefault("count", 1);
        Object from = map.get("fromNickname");
        String prefix = from != null ? "好友「" + from + "」" : "好友";
        return prefix + "向你分享了 " + count + " 条行程，点击查看并一键导入";
      }
      Object title = map.get("title");
      if (title != null && StringUtils.hasText(String.valueOf(title))) {
        return String.valueOf(title);
      }
    }
    return resolveTitle(type, null);
  }
}
