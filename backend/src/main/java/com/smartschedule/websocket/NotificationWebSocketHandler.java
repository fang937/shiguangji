package com.smartschedule.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** 实时通知 WebSocket 处理器（授权变更、提醒推送、好友分享、心跳保活） */
@Slf4j
@Component
public class NotificationWebSocketHandler extends TextWebSocketHandler {

  public static final String ATTR_USER_ID = "userId";

  private static final Map<Long, Set<WebSocketSession>> SESSIONS = new ConcurrentHashMap<>();

  private final ObjectMapper objectMapper;

  public NotificationWebSocketHandler(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  @Override
  public void afterConnectionEstablished(WebSocketSession session) throws Exception {
    Long userId = (Long) session.getAttributes().get(ATTR_USER_ID);
    if (userId == null) {
      session.close(CloseStatus.NOT_ACCEPTABLE);
      return;
    }
    SESSIONS.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
    log.info("WebSocket 连接建立, userId={}, sessionId={}", userId, session.getId());
  }

  @Override
  protected void handleTextMessage(WebSocketSession session, TextMessage message) {
    String payload = message.getPayload();
    if ("ping".equalsIgnoreCase(payload) || payload.contains("\"ping\"")) {
      try {
        synchronized (session) {
          if (session.isOpen()) {
            session.sendMessage(new TextMessage("{\"type\":\"pong\"}"));
          }
        }
      } catch (Exception e) {
        log.debug("心跳响应失败: {}", e.getMessage());
      }
    }
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    Long userId = (Long) session.getAttributes().get(ATTR_USER_ID);
    if (userId != null) {
      Set<WebSocketSession> set = SESSIONS.get(userId);
      if (set != null) {
        set.remove(session);
        if (set.isEmpty()) {
          SESSIONS.remove(userId);
        }
      }
    }
  }

  @Override
  public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
    log.warn("WebSocket 传输异常: {}", exception.getMessage());
    if (session.isOpen()) {
      session.close(CloseStatus.SERVER_ERROR);
    }
  }

  public boolean isOnline(Long userId) {
    Set<WebSocketSession> set = SESSIONS.get(userId);
    if (set == null || set.isEmpty()) {
      return false;
    }
    return set.stream().anyMatch(WebSocketSession::isOpen);
  }

  /** 向指定用户推送消息，返回是否至少投递到一个在线会话 */
  public boolean sendToUser(Long userId, Object payload) {
    Set<WebSocketSession> set = SESSIONS.get(userId);
    if (set == null || set.isEmpty()) {
      return false;
    }
    String text;
    try {
      text = objectMapper.writeValueAsString(payload);
    } catch (Exception e) {
      log.warn("消息序列化失败", e);
      return false;
    }
    boolean delivered = false;
    for (WebSocketSession session : set) {
      if (!session.isOpen()) {
        set.remove(session);
        continue;
      }
      try {
        synchronized (session) {
          session.sendMessage(new TextMessage(text));
          delivered = true;
        }
      } catch (Exception e) {
        log.warn("WebSocket 推送失败, userId={}", userId, e);
      }
    }
    return delivered;
  }

  /** 向所有在线会话广播轻量消息（如 APP 新版本发布提醒） */
  public int broadcast(Object payload) {
    if (SESSIONS.isEmpty()) {
      return 0;
    }
    String text;
    try {
      text = objectMapper.writeValueAsString(payload);
    } catch (Exception e) {
      log.warn("广播消息序列化失败", e);
      return 0;
    }
    int count = 0;
    for (Set<WebSocketSession> set : SESSIONS.values()) {
      for (WebSocketSession session : set) {
        if (!session.isOpen()) {
          set.remove(session);
          continue;
        }
        try {
          synchronized (session) {
            session.sendMessage(new TextMessage(text));
            count++;
          }
        } catch (Exception e) {
          log.debug("WebSocket 广播失败: {}", e.getMessage());
        }
      }
    }
    return count;
  }
}
