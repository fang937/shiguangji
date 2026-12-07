package com.smartschedule.websocket;

import cn.dev33.satoken.stp.StpUtil;
import java.util.Map;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

/** WebSocket 握手鉴权：从 ?token=xxx 中校验 Sa-Token 登录状态 */
public class WebSocketAuthInterceptor implements HandshakeInterceptor {

  @Override
  public boolean beforeHandshake(
      ServerHttpRequest request,
      ServerHttpResponse response,
      WebSocketHandler wsHandler,
      Map<String, Object> attributes) {
    String token =
        UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams().getFirst("token");
    if (token == null || token.isEmpty()) {
      return false;
    }
    Object loginId = StpUtil.getLoginIdByToken(token);
    if (loginId == null) {
      return false;
    }
    attributes.put(NotificationWebSocketHandler.ATTR_USER_ID, Long.valueOf(loginId.toString()));
    return true;
  }

  @Override
  public void afterHandshake(
      ServerHttpRequest request,
      ServerHttpResponse response,
      WebSocketHandler wsHandler,
      Exception exception) {
    // no-op
  }
}
