package com.smartschedule.service;

import cn.hutool.json.JSONUtil;
import com.aliyuncs.DefaultAcsClient;
import com.aliyuncs.IAcsClient;
import com.aliyuncs.dysmsapi.model.v20170525.SendSmsRequest;
import com.aliyuncs.dysmsapi.model.v20170525.SendSmsResponse;
import com.aliyuncs.profile.DefaultProfile;
import com.smartschedule.config.SmartScheduleProperties;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 短信通道：阿里云短信（未配置 AccessKey 时退化为日志输出，不影响主流程） */
@Slf4j
@Service
public class SmsService {

  private static final String PROVIDER_ALIYUN = "aliyun";

  private final SmartScheduleProperties properties;
  private volatile IAcsClient client;

  public SmsService(SmartScheduleProperties properties) {
    this.properties = properties;
  }

  public boolean isEnabled() {
    SmartScheduleProperties.Sms sms = properties.getSms();
    return !sms.isDevMode()
        && PROVIDER_ALIYUN.equalsIgnoreCase(sms.getProvider())
        && StringUtils.hasText(sms.getAccessKeyId())
        && StringUtils.hasText(sms.getAccessKeySecret())
        && StringUtils.hasText(sms.getSignName())
        && StringUtils.hasText(sms.getTemplateCode());
  }

  /** 发送登录验证码 */
  public boolean sendVerifyCode(String phone, String code) {
    Map<String, String> params = new HashMap<>();
    params.put("code", code);
    return send(phone, params);
  }

  /** 发送行程提醒短信（超时级别才发，避免打扰） */
  public boolean sendReminder(String phone, String title, String time) {
    Map<String, String> params = new HashMap<>();
    params.put("title", title);
    params.put("time", time);
    return send(phone, params);
  }

  private boolean send(String phone, Map<String, String> templateParams) {
    if (!isEnabled()) {
      log.info("短信未启用（dev-mode 或缺少配置），跳过发送 phone={}", mask(phone));
      return false;
    }
    try {
      SendSmsRequest request = new SendSmsRequest();
      request.setPhoneNumbers(phone);
      request.setSignName(properties.getSms().getSignName());
      request.setTemplateCode(properties.getSms().getTemplateCode());
      request.setTemplateParam(JSONUtil.toJsonStr(templateParams));
      SendSmsResponse response = client().getAcsResponse(request);
      boolean ok = response != null && "OK".equalsIgnoreCase(response.getCode());
      if (!ok) {
        log.warn(
            "短信发送失败 phone={}, code={}, message={}",
            mask(phone),
            response == null ? null : response.getCode(),
            response == null ? null : response.getMessage());
      }
      return ok;
    } catch (Exception e) {
      log.warn("短信发送异常 phone={}: {}", mask(phone), e.getMessage());
      return false;
    }
  }

  private IAcsClient client() {
    if (client == null) {
      synchronized (this) {
        if (client == null) {
          DefaultProfile profile =
              DefaultProfile.getProfile(
                  "cn-hangzhou",
                  properties.getSms().getAccessKeyId(),
                  properties.getSms().getAccessKeySecret());
          client = new DefaultAcsClient(profile);
        }
      }
    }
    return client;
  }

  private String mask(String phone) {
    if (!StringUtils.hasText(phone) || phone.length() < 7) {
      return phone;
    }
    return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
  }
}
