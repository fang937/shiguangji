package com.smartschedule.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.BusinessException;
import com.smartschedule.config.SmartScheduleProperties;
import com.smartschedule.dto.LoginRequest;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.vo.LoginVO;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/** 登录认证：手机号验证码登录（Sa-Token 签发 token） */
@Slf4j
@Service
public class AuthService {

  private static final String CODE_PREFIX = "sms:code:";

  private final StringRedisTemplate redisTemplate;
  private final UserMapper userMapper;
  private final SmartScheduleProperties properties;
  private final SmsService smsService;

  public AuthService(
      StringRedisTemplate redisTemplate,
      UserMapper userMapper,
      SmartScheduleProperties properties,
      SmsService smsService) {
    this.redisTemplate = redisTemplate;
    this.userMapper = userMapper;
    this.properties = properties;
    this.smsService = smsService;
  }

  /** 发送验证码。演示模式直接返回验证码，生产模式通过短信服务下发并返回 null。 */
  public String sendCode(String phone) {
    String code = RandomUtil.randomNumbers(6);
    redisTemplate
        .opsForValue()
        .set(CODE_PREFIX + phone, code, Duration.ofSeconds(properties.getSms().getExpireSeconds()));
    if (properties.getSms().isDevMode()) {
      log.info("演示模式验证码 phone={}, code={}", phone, code);
      return code;
    }
    if (!smsService.sendVerifyCode(phone, code)) {
      throw new BusinessException("验证码发送失败，请稍后重试");
    }
    return null;
  }

  public LoginVO login(LoginRequest request) {
    String cached = redisTemplate.opsForValue().get(CODE_PREFIX + request.getPhone());
    if (cached == null || !cached.equals(request.getCode())) {
      throw new BusinessException("验证码错误或已过期");
    }
    redisTemplate.delete(CODE_PREFIX + request.getPhone());

    User user =
        userMapper.selectOne(
            Wrappers.<User>lambdaQuery().eq(User::getPhone, request.getPhone()).last("limit 1"));
    if (user == null) {
      user = new User();
      user.setPhone(request.getPhone());
      user.setNickname("用户" + request.getPhone().substring(7));
      user.setRole(0);
      user.setStatus(1);
      userMapper.insert(user);
    }
    if (!Objects.equals(user.getStatus(), 1)) {
      throw new BusinessException("账号已被禁用，请联系管理员");
    }

    User update = new User();
    update.setId(user.getId());
    update.setLastLoginTime(LocalDateTime.now());
    userMapper.updateById(update);
    user.setLastLoginTime(update.getLastLoginTime());

    StpUtil.login(user.getId());
    return new LoginVO(StpUtil.getTokenValue(), StpUtil.getTokenName(), user);
  }
}
