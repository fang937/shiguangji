package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.BusinessException;
import com.smartschedule.config.SmartScheduleProperties;
import com.smartschedule.entity.SysConfig;
import com.smartschedule.mapper.SysConfigMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 运行时 AI / ASR / PP-OCR 配置与密钥管理（参照 system 项目 OcrProviderResolver 规范）：
 * - 密钥写入后立即更新 SmartScheduleProperties 并持久化至 sys_config（优先于环境变量）；
 * - 管理员仅看到掩码（前4后4），绝不回显完整密钥；
 * - 非管理员调用 snapshot(false) 时完全剔除所有敏感密钥项，确保不泄漏任何密钥信息。
 */
@Slf4j
@Service
public class RuntimeConfigService {

  private static final List<String> SENSITIVE_TOKENS =
      List.of("api-key", "api_key", "apikey", "secret", "token", "password", "access-key", "access_key");

  private final SmartScheduleProperties properties;
  private final SysConfigMapper sysConfigMapper;
  private final List<RuntimeTarget> targets;

  public RuntimeConfigService(
      SmartScheduleProperties properties, SysConfigMapper sysConfigMapper) {
    this.properties = properties;
    this.sysConfigMapper = sysConfigMapper;
    this.targets = buildTargets();
  }

  private List<RuntimeTarget> buildTargets() {
    SmartScheduleProperties.Deepseek deepseek = properties.getAi().getDeepseek();
    SmartScheduleProperties.Asr asr = properties.getAi().getAsr();
    SmartScheduleProperties.PpOcr ppocr = properties.getPpocr();
    return List.of(
        new RuntimeTarget(
            "deepseek-api-key",
            "ai.deepseek.api-key",
            null,
            "AI 大模型",
            "DeepSeek API Key",
            true,
            "DeepSeek API Key（sk- 开头）",
            "DeepSeek API Key（管理端写入，优先于环境变量）",
            deepseek::getApiKey,
            deepseek::setApiKey),
        new RuntimeTarget(
            "deepseek-base-url",
            "ai.deepseek.base-url",
            null,
            "AI 大模型",
            "DeepSeek 接口地址",
            false,
            "如 https://api.deepseek.com",
            "DeepSeek 接口地址",
            deepseek::getBaseUrl,
            deepseek::setBaseUrl),
        new RuntimeTarget(
            "deepseek-model",
            "ai.deepseek.model",
            null,
            "AI 大模型",
            "DeepSeek 模型",
            false,
            "如 deepseek-chat",
            "DeepSeek 调用模型",
            deepseek::getModel,
            deepseek::setModel),
        new RuntimeTarget(
            "asr-api-key",
            "ai.asr.api-key",
            null,
            "语音转写 ASR",
            "ASR API Key",
            true,
            "硅基流动 / OpenAI 兼容语音转写 Key",
            "语音转写 ASR API Key（管理端写入，优先于环境变量）",
            asr::getApiKey,
            asr::setApiKey),
        new RuntimeTarget(
            "asr-api-url",
            "ai.asr.api-url",
            null,
            "语音转写 ASR",
            "ASR 接口地址",
            false,
            "如 https://api.siliconflow.cn/v1/audio/transcriptions",
            "语音转写 ASR 接口地址",
            asr::getApiUrl,
            asr::setApiUrl),
        new RuntimeTarget(
            "asr-model",
            "ai.asr.model",
            null,
            "语音转写 ASR",
            "ASR 模型",
            false,
            "如 FunAudioLLM/SenseVoiceSmall",
            "语音转写 ASR 模型",
            asr::getModel,
            asr::setModel),
        new RuntimeTarget(
            "ppocr-api-key",
            "ppocr.api-key",
            "ppocr_api_key",
            "课表识图 OCR",
            "PP-OCR API Key",
            true,
            "百度 AI Studio PP-OCR Access Token",
            "PP-OCR API Key（管理端写入，优先于环境变量）",
            ppocr::getApiKey,
            ppocr::setApiKey),
        new RuntimeTarget(
            "ppocr-api-url",
            "ppocr.api-url",
            null,
            "课表识图 OCR",
            "PP-OCR 接口地址",
            false,
            "如 https://paddleocr.aistudio-app.com/api/v2/ocr/jobs",
            "PP-OCR 异步任务接口地址",
            ppocr::getApiUrl,
            ppocr::setApiUrl),
        new RuntimeTarget(
            "ppocr-model",
            "ppocr.model",
            null,
            "课表识图 OCR",
            "PP-OCR 模型",
            false,
            "如 PP-StructureV3",
            "PP-OCR 文档解析模型",
            ppocr::getModel,
            ppocr::setModel));
  }

  public static boolean isSensitiveKey(String key) {
    if (!StringUtils.hasText(key)) {
      return false;
    }
    String lower = key.toLowerCase(Locale.ROOT);
    for (String token : SENSITIVE_TOKENS) {
      if (lower.contains(token)) {
        return true;
      }
    }
    return false;
  }

  public static String maskSecret(String value) {
    if (!StringUtils.hasText(value)) {
      return "";
    }
    String trimmed = value.trim();
    if (trimmed.length() <= 8) {
      return "****";
    }
    return trimmed.substring(0, 4) + "****" + trimmed.substring(trimmed.length() - 4);
  }

  /** 启动时恢复 sys_config 中保存过的运行时配置覆盖 */
  @PostConstruct
  void restoreFromDb() {
    try {
      List<SysConfig> rows = sysConfigMapper.selectList(null);
      if (rows == null || rows.isEmpty()) {
        return;
      }
      Map<String, String> dbValues = new LinkedHashMap<>();
      for (SysConfig row : rows) {
        if (row != null && StringUtils.hasText(row.getConfigKey())) {
          dbValues.put(row.getConfigKey().trim(), row.getConfigValue());
        }
      }
      for (RuntimeTarget target : targets) {
        String val = dbValues.get(target.configKey);
        if (!StringUtils.hasText(val) && target.legacyConfigKey != null) {
          val = dbValues.get(target.legacyConfigKey);
        }
        if (StringUtils.hasText(val)) {
          target.setter.accept(val.trim());
        }
      }
      log.info("运行时 AI/ASR/PP-OCR 配置覆盖已校验");
    } catch (Exception e) {
      log.warn("读取运行时配置覆盖失败（忽略，沿用环境变量）: {}", e.getMessage());
    }
  }

  /** 按角色返回运行时配置快照：管理员看到掩码，非管理员完全隐藏敏感密钥项 */
  public Map<String, Object> snapshot(boolean isAdmin) {
    List<Map<String, Object>> items = new ArrayList<>();
    int hiddenSecretCount = 0;
    for (RuntimeTarget target : targets) {
      if (target.sensitive) {
        hiddenSecretCount++;
        if (!isAdmin) {
          continue;
        }
      }
      String current = target.getter.get();
      boolean configured = StringUtils.hasText(current);
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("target", target.target);
      row.put("configKey", target.configKey);
      row.put("group", target.group);
      row.put("label", target.label);
      row.put("sensitive", target.sensitive);
      row.put("configured", configured);
      row.put("placeholder", target.placeholder);
      if (target.sensitive) {
        row.put("maskedValue", maskSecret(current));
      } else {
        row.put("value", current == null ? "" : current);
      }
      items.add(row);
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("isAdmin", isAdmin);
    result.put("canManageSecrets", isAdmin);
    result.put("hiddenSecretCount", hiddenSecretCount);
    result.put("items", items);
    return result;
  }

  /** 管理员写入单个运行时配置或 API Key：立即生效并持久化至 sys_config */
  public Map<String, Object> updateTarget(String targetOrConfigKey, String rawValue) {
    RuntimeTarget target = resolveTarget(targetOrConfigKey);
    if (target == null) {
      throw new BusinessException("不支持的配置项：" + targetOrConfigKey);
    }
    String val = rawValue == null ? "" : rawValue.trim();
    if (target.sensitive && val.isEmpty()) {
      throw new BusinessException("密钥不能为空，如需替换请填入新的密钥");
    }
    if (!target.sensitive && val.isEmpty()) {
      throw new BusinessException("配置值不能为空");
    }

    target.setter.accept(val);
    upsertConfig(target.configKey, val, target.remark);
    log.info(
        "运行时配置 {} ({}) 已更新（{}）",
        target.target,
        target.configKey,
        target.sensitive ? maskSecret(val) : val);

    Map<String, Object> res = new LinkedHashMap<>();
    res.put("target", target.target);
    res.put("configKey", target.configKey);
    res.put("configured", true);
    if (target.sensitive) {
      res.put("maskedValue", maskSecret(val));
    } else {
      res.put("value", val);
    }
    return res;
  }

  /** 通用 /configs/{key} 更新时同步热刷新受管运行时属性 */
  public void applyIfManagedConfigKey(String configKey, String value) {
    RuntimeTarget target = resolveTarget(configKey);
    if (target == null) {
      return;
    }
    String val = value == null ? "" : value.trim();
    if (StringUtils.hasText(val)) {
      target.setter.accept(val);
    }
  }

  private RuntimeTarget resolveTarget(String name) {
    if (!StringUtils.hasText(name)) {
      return null;
    }
    String key = name.trim().toLowerCase(Locale.ROOT);
    for (RuntimeTarget t : targets) {
      if (t.target.equalsIgnoreCase(key)
          || t.configKey.equalsIgnoreCase(key)
          || (t.legacyConfigKey != null && t.legacyConfigKey.equalsIgnoreCase(key))) {
        return t;
      }
    }
    return null;
  }

  private void upsertConfig(String configKey, String value, String remark) {
    SysConfig existing =
        sysConfigMapper.selectOne(
            Wrappers.<SysConfig>lambdaQuery().eq(SysConfig::getConfigKey, configKey).last("limit 1"));
    if (existing == null) {
      SysConfig created = new SysConfig();
      created.setConfigKey(configKey);
      created.setConfigValue(value);
      created.setRemark(remark);
      sysConfigMapper.insert(created);
    } else {
      existing.setConfigValue(value);
      if (!StringUtils.hasText(existing.getRemark())) {
        existing.setRemark(remark);
      }
      sysConfigMapper.updateById(existing);
    }
  }

  private static final class RuntimeTarget {
    private final String target;
    private final String configKey;
    private final String legacyConfigKey;
    private final String group;
    private final String label;
    private final boolean sensitive;
    private final String placeholder;
    private final String remark;
    private final Supplier<String> getter;
    private final Consumer<String> setter;

    private RuntimeTarget(
        String target,
        String configKey,
        String legacyConfigKey,
        String group,
        String label,
        boolean sensitive,
        String placeholder,
        String remark,
        Supplier<String> getter,
        Consumer<String> setter) {
      this.target = target;
      this.configKey = configKey;
      this.legacyConfigKey = legacyConfigKey;
      this.group = group;
      this.label = label;
      this.sensitive = sensitive;
      this.placeholder = placeholder;
      this.remark = remark;
      this.getter = getter;
      this.setter = setter;
    }
  }
}
