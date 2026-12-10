package com.smartschedule.service;

import com.smartschedule.entity.User;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.websocket.NotificationWebSocketHandler;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 消息推送：WebSocket 在线推送 + UniPush 2.0 离线补发（两者可同时生效） */
@Slf4j
@Service
public class PushService {

  private final NotificationWebSocketHandler webSocketHandler;
  private final UniPushClient uniPushClient;
  private final UserMapper userMapper;

  public PushService(
      NotificationWebSocketHandler webSocketHandler,
      UniPushClient uniPushClient,
      UserMapper userMapper) {
    this.webSocketHandler = webSocketHandler;
    this.uniPushClient = uniPushClient;
    this.userMapper = userMapper;
  }

  public void push(Long userId, String type, Object data) {
    Map<String, Object> message = new HashMap<>();
    message.put("type", type);
    message.put("data", data);
    message.put("time", LocalDateTime.now().toString());
    webSocketHandler.sendToUser(userId, message);

    // 用户离线 / 未打开 APP 时通过厂商通道补发
    if (uniPushClient.isEnabled()) {
      User user = userMapper.selectById(userId);
      if (user != null && StringUtils.hasText(user.getPushCid())) {
        uniPushClient.pushToCid(user.getPushCid(), titleOf(type), bodyOf(data), message);
      }
    }
    log.info("推送消息 userId={}, type={}", userId, type);
  }

  private String titleOf(String type) {
    return switch (type) {
      case "reminder" -> "行程提醒";
      case "grant_changed", "grant_revoked" -> "授权变更";
      case "friend_request", "friend_accepted" -> "好友通知";
      case "share_link" -> "好友分享";
      case "schedule_replan" -> "行程变更建议";
      default -> "智能行程协同";
    };
  }

  @SuppressWarnings("unchecked")
  private String bodyOf(Object data) {
    if (data instanceof Map<?, ?> map) {
      Object message = ((Map<String, Object>) map).get("message");
      if (message != null) {
        return String.valueOf(message);
      }
      Object title = ((Map<String, Object>) map).get("title");
      if (title != null) {
        return String.valueOf(title);
      }
    }
    return titleOf("default");
  }
}
