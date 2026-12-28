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
  private Reminder reminder = new Reminder();
  private Push push = new Push();
  private Release release = new Release();
  private PpOcr ppocr = new PpOcr();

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

  /** UniPush 2.0（个推 + 华为/荣耀/小米/OPPO/vivo/魅族厂商通道）服务端配置 */
  @Data
  public static class UniPush {
    private String appId;
    private String appKey;
    private String masterSecret;
    private String baseUrl = "https://restapi.getui.com";
    /** Android 包名，用于构造厂商离线通知 Intent 跳转 */
    private String packageName = "com.smartschedule.app";
    /** 华为/荣耀桌面角标入口 Activity */
    private String badgeClass = "io.dcloud.PandoraEntry";
    /** Android 8+ 默认高优先级通知渠道 ID（需与客户端创建一致） */
    private String channelId = "smartschedule_important";
    /** Android 8+ 默认高优先级通知渠道名称 */
    private String channelName = "行程提醒与好友分享";
    /** 离线消息保留时长（默认 24 小时） */
    private long ttlMillis = 86400000L;
    /** 华为 HMS 消息分类（IM / WORK / PLAY_VOICE 等） */
    private String hwCategory = "WORK";
    /** 荣耀推送重要级别（NORMAL / LOW） */
    private String hoImportance = "NORMAL";
    /** 小米高优先级渠道 ID */
    private String xmChannelId = "smartschedule_important";
    /** OPPO 高优先级渠道 ID */
    private String oppoChannelId = "smartschedule_important";
    /** OPPO 消息分类（IM / ACCOUNT / ORDER / SCHEDULE 等） */
    private String oppoCategory = "IM";
    /** vivo 消息分类（0=运营消息, 1=系统消息） */
    private int vivoClassification = 1;
    /** vivo 细分场景分类（IM / SCHEDULE / ORDER 等） */
    private String vivoCategory = "IM";
  }

  @Data
  public static class Ai {
    private Deepseek deepseek = new Deepseek();
    private Asr asr = new Asr();
  }

  @Data
  public static class Asr {
    private String apiUrl = "https://api.siliconflow.cn/v1/audio/transcriptions";
    private String apiKey;
    private String model = "FunAudioLLM/SenseVoiceSmall";
    private boolean allowNoKey = false;
    private long timeoutMillis = 30000;
  }

  @Data
  public static class Deepseek {
    private String baseUrl = "https://api.deepseek.com";
    private String apiKey;
    private String model = "deepseek-chat";
    private long timeoutMillis = 15000;
  }

  @Data
  public static class Reminder {
    private int defaultOffsetMinutes = 15;
    private long scanIntervalMillis = 60000;
  }

  /** APP 安装包与热更新包本地存储配置 */
  @Data
  public static class Release {
    private String storageDir = "./data/releases";
  }

  /** Baidu AI Studio PP-OCR (PP-StructureV3) 文档课表识别配置 */
  @Data
  public static class PpOcr {
    private String apiUrl = "https://paddleocr.aistudio-app.com/api/v2/ocr/jobs";
    private String apiKey;
    private String model = "PP-StructureV3";
    private long pollIntervalMillis = 1500L;
    private long maxWaitMillis = 90000L;
    private int maxFileSizeMb = 20;
  }
}
