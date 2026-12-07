package com.smartschedule.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 项目自定义配置 */
@Data
@Component
@ConfigurationProperties(prefix = "smart-schedule")
public class SmartScheduleProperties {

  private Sms sms = new Sms();
  private Ai ai = new Ai();
  private MapConfig map = new MapConfig();
  private Reminder reminder = new Reminder();
  private Push push = new Push();

  @Data
  public static class Sms {
    /** 演示模式：验证码直接返回给客户端；接入短信服务商后改为 false */
    private boolean devMode = true;

    private long expireSeconds = 300;

    /** 服务商：aliyun，为空则仅打日志 */
    private String provider;

    private String accessKeyId;
    private String accessKeySecret;
    private String signName;
    private String templateCode;
  }

  @Data
  public static class Push {
    private UniPush unipush = new UniPush();
  }

  /** UniPush 2.0（个推）服务端配置 */
  @Data
  public static class UniPush {
    private String appId;
    private String appKey;
    private String masterSecret;
    private String baseUrl = "https://restapi.getui.com";
  }

  @Data
  public static class Ai {
    private Deepseek deepseek = new Deepseek();
  }

  @Data
  public static class Deepseek {
    private String baseUrl = "https://api.deepseek.com";
    private String apiKey;
    private String model = "deepseek-chat";
    private long timeoutMillis = 15000;
  }

  @Data
  public static class MapConfig {
    private Amap amap = new Amap();
  }

  @Data
  public static class Amap {
    private String key;
  }

  @Data
  public static class Reminder {
    private int defaultOffsetMinutes = 15;
    private long scanIntervalMillis = 60000;
  }
}
