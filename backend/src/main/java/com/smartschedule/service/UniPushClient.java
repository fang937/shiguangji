package com.smartschedule.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.config.SmartScheduleProperties;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

/** UniPush 2.0（个推）服务端推送：用户离线时通过厂商通道补发。 未配置 appId/appKey/masterSecret 时自动降级为仅 WebSocket。 */
@Slf4j
@Service
public class UniPushClient {

  private static final String TOKEN_KEY = "unipush:token";

  private final RestTemplate restTemplate;
  private final SmartScheduleProperties properties;
  private final StringRedisTemplate redisTemplate;
  private final ObjectMapper objectMapper;

  public UniPushClient(
      RestTemplate restTemplate,
      SmartScheduleProperties properties,
      StringRedisTemplate redisTemplate,
      ObjectMapper objectMapper) {
    this.restTemplate = restTemplate;
    this.properties = properties;
    this.redisTemplate = redisTemplate;
    this.objectMapper = objectMapper;
  }

  public boolean isEnabled() {
    SmartScheduleProperties.UniPush cfg = properties.getPush().getUnipush();
    return StringUtils.hasText(cfg.getAppId())
        && StringUtils.hasText(cfg.getAppKey())
        && StringUtils.hasText(cfg.getMasterSecret());
  }

  /** 单推：按客户端 CID 推送到指定设备 */
  public boolean pushToCid(String cid, String title, String content, Map<String, Object> payload) {
    if (!isEnabled() || !StringUtils.hasText(cid)) {
      return false;
    }
    try {
      String token = token();
      if (!StringUtils.hasText(token)) {
        return false;
      }
      SmartScheduleProperties.UniPush cfg = properties.getPush().getUnipush();
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("request_id", UUID.randomUUID().toString().replace("-", ""));
      body.put("audience", Map.of("cid", List.of(cid)));
      Map<String, Object> pushMessage = new LinkedHashMap<>();
      pushMessage.put(
          "notification",
          Map.of(
              "title", title,
              "body", content,
              "click_type", "startapp"));
      if (payload != null && !payload.isEmpty()) {
        pushMessage.put("transmission", objectMapper.writeValueAsString(payload));
      }
      body.put("push_message", pushMessage);
      HttpHeaders headers = new HttpHeaders();
      headers.setContentType(MediaType.APPLICATION_JSON);
      headers.set("token", token);
      String url = cfg.getBaseUrl() + "/v2/" + cfg.getAppId() + "/push/single/cid";
      Map<?, ?> response =
          restTemplate.postForObject(url, new HttpEntity<>(body, headers), Map.class);
      Object code = response == null ? null : response.get("code");
      boolean ok = code != null && "0".equals(String.valueOf(code));
      if (!ok) {
        log.warn("UniPush 推送失败 cid={}, response={}", cid, response);
      }
      return ok;
    } catch (Exception e) {
      log.warn("UniPush 推送异常 cid={}: {}", cid, e.getMessage());
      return false;
    }
  }

  /** 获取鉴权 token，缓存 23 小时 */
  private String token() {
    String cached = redisTemplate.opsForValue().get(TOKEN_KEY);
    if (StringUtils.hasText(cached)) {
      return cached;
    }
    SmartScheduleProperties.UniPush cfg = properties.getPush().getUnipush();
    long timestamp = System.currentTimeMillis();
    String sign =
        DigestUtils.md5DigestAsHex(
            (cfg.getAppKey() + timestamp + cfg.getMasterSecret()).getBytes(StandardCharsets.UTF_8));
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("sign", sign);
    body.put("timestamp", String.valueOf(timestamp));
    body.put("appkey", cfg.getAppKey());

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    String url = cfg.getBaseUrl() + "/v2/" + cfg.getAppId() + "/auth";
    Map<?, ?> response =
        restTemplate.postForObject(url, new HttpEntity<>(body, headers), Map.class);
    if (response == null || response.get("data") == null) {
      return null;
    }
    @SuppressWarnings("unchecked")
    Map<String, Object> data = (Map<String, Object>) response.get("data");
    Object token = data.get("token");
    if (token == null) {
      return null;
    }
    String value = String.valueOf(token);
    long expire = 23L * 3600;
    Object expireTime = data.get("expire_time");
    if (expireTime != null) {
      try {
        long seconds =
            Long.parseLong(String.valueOf(expireTime))
                - TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis());
        expire = Math.max(60, Math.min(expire, seconds - 300));
      } catch (NumberFormatException ignored) {
        // 使用默认 23 小时
      }
    }
    redisTemplate.opsForValue().set(TOKEN_KEY, value, Duration.ofSeconds(expire));
    return value;
  }
}
