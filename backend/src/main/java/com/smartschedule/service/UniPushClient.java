package com.smartschedule.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartschedule.config.SmartScheduleProperties;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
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
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

/**
 * UniPush 2.0（个推 REST API v2）多厂商离线推送客户端：
 * - 修复个推 v2 鉴权签名为标准 SHA-256；
 * - 适配华为（HW）、荣耀（HO）、小米（XM）、OPPO（OP）、vivo（VV）、魅族（MZ）厂商通道及 iOS APNs；
 * - 在线优先走长连接，离线自动走各手机厂商系统通道并支持通知点击直达业务页；
 * - 未配置 appId / appKey / masterSecret 时自动降级为 WebSocket + 站内收件箱 + 本地通知渠道。
 */
@Slf4j
@Service
public class UniPushClient {

  private static final String TOKEN_KEY = "unipush:token";

  private static final List<String> SUPPORTED_VENDORS =
      List.of("huawei", "honor", "xiaomi", "oppo", "vivo", "meizu", "android_native");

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

  public List<String> supportedVendors() {
    return SUPPORTED_VENDORS;
  }

  public Map<String, Object> channelInfo() {
    SmartScheduleProperties.UniPush cfg = properties.getPush().getUnipush();
    Map<String, Object> info = new LinkedHashMap<>();
    info.put("channelId", cfg.getChannelId());
    info.put("channelName", cfg.getChannelName());
    info.put("packageName", cfg.getPackageName());
    info.put("supportedVendors", SUPPORTED_VENDORS);
    info.put("vendorMode", isEnabled() ? "unipush_v2_multivendor" : "ws_and_native_channel");
    return info;
  }

  /** 单推：按客户端 CID 推送到指定设备（同时携带在线消息体与华为/荣耀/小米/OPPO/vivo/魅族厂商离线通道） */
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
      Map<String, Object> body = buildPushBody(cid, title, content, payload, cfg);

      HttpHeaders headers = new HttpHeaders();
      headers.setContentType(MediaType.APPLICATION_JSON);
      headers.set("token", token);
      String url = cfg.getBaseUrl() + "/v2/" + cfg.getAppId() + "/push/single/cid";
      Map<?, ?> response =
          restTemplate.postForObject(url, new HttpEntity<>(body, headers), Map.class);
      Object code = response == null ? null : response.get("code");
      boolean ok = code != null && "0".equals(String.valueOf(code));
      if (!ok) {
        log.warn("UniPush 多厂商推送失败 cid={}, response={}", cid, response);
      }
      return ok;
    } catch (Exception e) {
      log.warn("UniPush 多厂商推送异常 cid={}: {}", cid, e.getMessage());
      return false;
    }
  }

  /** 构造符合个推 REST v2 规范的多厂商推送报文（便于单测与离线通道调试） */
  Map<String, Object> buildPushBody(
      String cid,
      String title,
      String content,
      Map<String, Object> payload,
      SmartScheduleProperties.UniPush cfg)
      throws Exception {
    String safeTitle = StringUtils.hasText(title) ? title : "拾光集通知";
    String safeBody = StringUtils.hasText(content) ? content : safeTitle;
    String payloadJson =
        payload != null && !payload.isEmpty() ? objectMapper.writeValueAsString(payload) : "{}";
    String intentUri = buildIntentUri(cfg.getPackageName(), safeTitle, safeBody, payloadJson);

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("request_id", UUID.randomUUID().toString().replace("-", ""));

    // 下发策略：1 = 在线走个推长连接，离线自动转各大手机厂商系统通道
    Map<String, Object> strategy = new LinkedHashMap<>();
    strategy.put("default", 1);
    Map<String, Object> settings = new LinkedHashMap<>();
    settings.put("ttl", cfg.getTtlMillis());
    settings.put("strategy", strategy);
    body.put("settings", settings);

    body.put("audience", Map.of("cid", List.of(cid)));

    // 1. 在线通知体（个推在线通道）
    Map<String, Object> onlineNotify = new LinkedHashMap<>();
    onlineNotify.put("title", safeTitle);
    onlineNotify.put("body", safeBody);
    onlineNotify.put("click_type", "payload");
    onlineNotify.put("payload", payloadJson);
    onlineNotify.put("channel_id", cfg.getChannelId());
    onlineNotify.put("channel_name", cfg.getChannelName());
    onlineNotify.put("channel_level", 4);

    Map<String, Object> pushMessage = new LinkedHashMap<>();
    pushMessage.put("notification", onlineNotify);
    body.put("push_message", pushMessage);

    // 2. 离线多厂商通道（HW / HO / XM / OP / VV / MZ + iOS APNs）
    Map<String, Object> upsNotification = new LinkedHashMap<>();
    upsNotification.put("title", safeTitle);
    upsNotification.put("body", safeBody);
    upsNotification.put("click_type", "intent");
    upsNotification.put("intent", intentUri);

    Map<String, Object> options = new LinkedHashMap<>();
    options.put(
        "ALL",
        Map.of(
            "/channel_id", cfg.getChannelId(),
            "/channel_name", cfg.getChannelName()));

    // 华为 HMS（HarmonyOS / EMUI）
    Map<String, Object> hw = new LinkedHashMap<>();
    hw.put("/message/android/notification/importance", "NORMAL");
    hw.put("/message/android/category", cfg.getHwCategory());
    hw.put("/message/android/notification/channel_id", cfg.getChannelId());
    hw.put("/message/android/notification/badge/add_num", 1);
    hw.put("/message/android/notification/badge/class", cfg.getBadgeClass());
    options.put("HW", hw);

    // 荣耀（MagicOS）
    Map<String, Object> ho = new LinkedHashMap<>();
    ho.put("/android/notification/importance", cfg.getHoImportance());
    ho.put("/android/notification/badge/add_num", 1);
    ho.put("/android/notification/badge/badge_class", cfg.getBadgeClass());
    options.put("HO", ho);

    // 小米 / 红米（HyperOS / MIUI）
    Map<String, Object> xm = new LinkedHashMap<>();
    xm.put("/extra.channel_id", cfg.getXmChannelId());
    xm.put("/extra.notify_foreground", "1");
    options.put("XM", xm);

    // OPPO / 一加 / 真我（ColorOS）
    Map<String, Object> op = new LinkedHashMap<>();
    op.put("/channel_id", cfg.getOppoChannelId());
    op.put("/category", cfg.getOppoCategory());
    op.put("/notify_level", 2);
    options.put("OP", op);

    // vivo / iQOO（OriginOS / FuntouchOS）
    Map<String, Object> vv = new LinkedHashMap<>();
    vv.put("/classification", cfg.getVivoClassification());
    vv.put("/category", cfg.getVivoCategory());
    options.put("VV", vv);

    // 魅族（Flyme）
    Map<String, Object> mz = new LinkedHashMap<>();
    mz.put("/notice_expand_type", 1);
    options.put("MZ", mz);

    Map<String, Object> ups = new LinkedHashMap<>();
    ups.put("notification", upsNotification);
    ups.put("options", options);

    Map<String, Object> pushChannel = new LinkedHashMap<>();
    pushChannel.put("android", Map.of("ups", ups));

    // iOS APNs 兼容字段
    Map<String, Object> ios = new LinkedHashMap<>();
    ios.put("type", "notify");
    ios.put("payload", payloadJson);
    ios.put("auto_badge", "+1");
    ios.put("aps", Map.of("alert", Map.of("title", safeTitle, "body", safeBody), "sound", "default"));
    pushChannel.put("ios", ios);

    body.put("push_channel", pushChannel);
    return body;
  }

  /** 生成 uni-app 标准 Android 厂商点击 Intent URI，携带 payload 供客户端冷启动解析跳转 */
  private String buildIntentUri(
      String packageName, String title, String content, String payloadJson) {
    String pkg = StringUtils.hasText(packageName) ? packageName.trim() : "com.smartschedule.app";
    String encodedTitle = URLEncoder.encode(title, StandardCharsets.UTF_8);
    String encodedBody = URLEncoder.encode(content, StandardCharsets.UTF_8);
    String encodedPayload = URLEncoder.encode(payloadJson, StandardCharsets.UTF_8);
    return "intent://io.dcloud.unipush/?"
        + "#Intent;scheme=unipush;launchFlags=0x4000000;"
        + "component="
        + pkg
        + "/io.dcloud.PandoraEntry;"
        + "S.UP-OL-SU=true;"
        + "S.title="
        + encodedTitle
        + ";"
        + "S.content="
        + encodedBody
        + ";"
        + "S.payload="
        + encodedPayload
        + ";end";
  }

  /** 获取个推 REST v2 鉴权 token（SHA-256 签名），缓存 23 小时 */
  private String token() {
    String cached = redisTemplate.opsForValue().get(TOKEN_KEY);
    if (StringUtils.hasText(cached)) {
      return cached;
    }
    SmartScheduleProperties.UniPush cfg = properties.getPush().getUnipush();
    long timestamp = System.currentTimeMillis();
    String sign = sha256Hex(cfg.getAppKey() + timestamp + cfg.getMasterSecret());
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

  private static String sha256Hex(String raw) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
      StringBuilder sb = new StringBuilder(hash.length * 2);
      for (byte b : hash) {
        sb.append(String.format("%02x", b));
      }
      return sb.toString();
    } catch (Exception e) {
      throw new IllegalStateException("SHA-256 计算失败", e);
    }
  }
}
