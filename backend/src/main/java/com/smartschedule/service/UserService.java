package com.smartschedule.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.BusinessException;
import com.smartschedule.dto.UserUpdateRequest;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.UserMapper;
import org.springframework.stereotype.Service;

/** 用户资料 / 免打扰时段 / 推送标识 */
@Service
public class UserService {

  private final UserMapper userMapper;

  public UserService(UserMapper userMapper) {
    this.userMapper = userMapper;
  }

  public User getProfile(Long userId) {
    User user = userMapper.selectById(userId);
    if (user == null) {
      throw new BusinessException("用户不存在");
    }
    return user;
  }

  public User updateProfile(Long userId, UserUpdateRequest request) {
    User user = getProfile(userId);
    if (Boolean.TRUE.equals(request.getClearQuiet())) {
      // 关闭免打扰：显式置空时段及日期规则（updateById 默认忽略 null 字段）
      userMapper.update(
          null,
          Wrappers.<User>lambdaUpdate()
              .eq(User::getId, userId)
              .set(User::getQuietStart, null)
              .set(User::getQuietEnd, null)
              .set(User::getQuietMode, null)
              .set(User::getQuietStartDate, null)
              .set(User::getQuietEndDate, null));
      return getProfile(userId);
    }
    if (request.getNickname() != null) {
      user.setNickname(request.getNickname());
    }
    if (request.getAvatar() != null) {
      user.setAvatar(request.getAvatar());
    }
    if (request.getQuietStart() != null) {
      user.setQuietStart(request.getQuietStart());
    }
    if (request.getQuietEnd() != null) {
      user.setQuietEnd(request.getQuietEnd());
    }
    if (request.getQuietMode() != null) {
      String mode = request.getQuietMode().trim();
      user.setQuietMode(mode);
      if ("daily".equals(mode)) {
        user.setQuietStartDate(null);
        user.setQuietEndDate(null);
      }
    }
    if (request.getQuietStartDate() != null) {
      user.setQuietStartDate(request.getQuietStartDate());
    }
    if (request.getQuietEndDate() != null) {
      user.setQuietEndDate(request.getQuietEndDate());
    }
    if (request.getPushCid() != null) {
      user.setPushCid(request.getPushCid());
    }
    if (request.getSemesterStartDate() != null) {
      user.setSemesterStartDate(request.getSemesterStartDate());
    }
    userMapper.updateById(user);
    if ("daily".equals(user.getQuietMode())) {
      userMapper.update(
          null,
          Wrappers.<User>lambdaUpdate()
              .eq(User::getId, userId)
              .set(User::getQuietStartDate, null)
              .set(User::getQuietEndDate, null));
    }
    return getProfile(userId);
  }

  public void logout() {
    StpUtil.logout();
  }
}
