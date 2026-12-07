package com.smartschedule.service;

import cn.dev33.satoken.stp.StpUtil;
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
    if (request.getPushCid() != null) {
      user.setPushCid(request.getPushCid());
    }
    userMapper.updateById(user);
    return user;
  }

  public void logout() {
    StpUtil.logout();
  }
}
