package com.smartschedule.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.BusinessException;
import com.smartschedule.config.SmartScheduleProperties;
import com.smartschedule.dto.LoginRequest;
import com.smartschedule.dto.PasswordLoginRequest;
import com.smartschedule.dto.SetPasswordRequest;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.vo.LoginVO;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 登录认证：支持手机号验证码登录与手机号密码登录（PBKDF2WithHmacSHA256 哈希 + Sa-Token 30天会话） */
@Slf4j
@Service
public class AuthService {

  private static final String CODE_PREFIX = "sms:code:";
  private static final int PBKDF2_ITERATIONS = 65536;
  private static final int PBKDF2_KEY_BITS = 256;
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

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

  /** 手机号 + 验证码登录（自动注册；可选同时设置登录密码） */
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
      if (StringUtils.hasText(request.getPassword()) && request.getPassword().trim().length() >= 6) {
        user.setPasswordHash(hashPassword(request.getPassword().trim()));
      }
      userMapper.insert(user);
    } else if (StringUtils.hasText(request.getPassword())
        && request.getPassword().trim().length() >= 6
        && !StringUtils.hasText(user.getPasswordHash())) {
      user.setPasswordHash(hashPassword(request.getPassword().trim()));
      User pwUpdate = new User();
      pwUpdate.setId(user.getId());
      pwUpdate.setPasswordHash(user.getPasswordHash());
      userMapper.updateById(pwUpdate);
    }

    return issueSession(user);
  }

  /** 手机号 + 密码登录 */
  public LoginVO loginByPassword(PasswordLoginRequest request) {
    User user =
        userMapper.selectOne(
            Wrappers.<User>lambdaQuery().eq(User::getPhone, request.getPhone()).last("limit 1"));
    if (user == null) {
      throw new BusinessException("该手机号尚未注册，请先使用验证码登录");
    }
    if (!StringUtils.hasText(user.getPasswordHash())) {
      throw new BusinessException("该账号尚未设置密码，请先用验证码登录后在「我的 → 设置登录密码」中设置");
    }
    if (!verifyPassword(request.getPassword(), user.getPasswordHash())) {
      throw new BusinessException("手机号或密码错误");
    }
    return issueSession(user);
  }

  /** 已登录用户设置或修改登录密码 */
  public void setPassword(Long userId, SetPasswordRequest request) {
    User user = userMapper.selectById(userId);
    if (user == null) {
      throw new BusinessException("用户不存在");
    }
    String newPwd = request.getNewPassword().trim();
    if (newPwd.length() < 6 || newPwd.length() > 32) {
      throw new BusinessException("密码长度需为 6-32 位");
    }
    if (StringUtils.hasText(user.getPasswordHash())) {
      if (!StringUtils.hasText(request.getOldPassword())
          || !verifyPassword(request.getOldPassword(), user.getPasswordHash())) {
        throw new BusinessException("原密码不正确");
      }
    }
    User update = new User();
    update.setId(userId);
    update.setPasswordHash(hashPassword(newPwd));
    userMapper.updateById(update);
  }

  private LoginVO issueSession(User user) {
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

  static String hashPassword(String rawPassword) {
    try {
      byte[] salt = new byte[16];
      SECURE_RANDOM.nextBytes(salt);
      byte[] hash = pbkdf2(rawPassword, salt);
      return toHex(salt) + ":" + toHex(hash);
    } catch (Exception e) {
      throw new IllegalStateException("密码加密失败", e);
    }
  }

  static boolean verifyPassword(String rawPassword, String stored) {
    if (!StringUtils.hasText(rawPassword) || !StringUtils.hasText(stored)) {
      return false;
    }
    String[] parts = stored.split(":");
    if (parts.length != 2) {
      return false;
    }
    try {
      byte[] salt = fromHex(parts[0]);
      byte[] expected = fromHex(parts[1]);
      byte[] actual = pbkdf2(rawPassword, salt);
      return MessageDigest.isEqual(expected, actual);
    } catch (Exception e) {
      return false;
    }
  }

  private static byte[] pbkdf2(String password, byte[] salt) throws Exception {
    PBEKeySpec spec =
        new PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS);
    SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
    return skf.generateSecret(spec).getEncoded();
  }

  private static String toHex(byte[] bytes) {
    StringBuilder sb = new StringBuilder(bytes.length * 2);
    for (byte b : bytes) {
      sb.append(String.format("%02x", b));
    }
    return sb.toString();
  }

  private static byte[] fromHex(String hex) {
    int len = hex.length();
    byte[] out = new byte[len / 2];
    for (int i = 0; i < len; i += 2) {
      out[i / 2] = (byte) Integer.parseInt(hex.substring(i, i + 2), 16);
    }
    return out;
  }
}
