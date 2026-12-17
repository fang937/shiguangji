package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Constants;
import com.smartschedule.common.ResultCode;
import com.smartschedule.entity.Friendship;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.FriendshipMapper;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.util.MaskUtil;
import com.smartschedule.vo.FriendVO;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;

/** 好友关系：申请 / 同意 / 拒绝 / 列表 */
@Service
public class FriendService {

  private final FriendshipMapper friendshipMapper;
  private final UserMapper userMapper;
  private final PushService pushService;

  public FriendService(
      FriendshipMapper friendshipMapper, UserMapper userMapper, PushService pushService) {
    this.friendshipMapper = friendshipMapper;
    this.userMapper = userMapper;
    this.pushService = pushService;
  }

  public Friendship request(Long userId, Long friendId) {
    if (Objects.equals(userId, friendId)) {
      throw new BusinessException("不能添加自己为好友");
    }
    User target = userMapper.selectById(friendId);
    if (target == null) {
      throw new BusinessException("用户不存在");
    }
    Friendship existing = findBetween(userId, friendId);
    if (existing != null) {
      if (Objects.equals(existing.getStatus(), Constants.FRIEND_ACCEPTED)) {
        throw new BusinessException("你们已经是好友");
      }
      if (Objects.equals(existing.getStatus(), Constants.FRIEND_PENDING)) {
        throw new BusinessException("好友申请已发送，等待对方确认");
      }
      existing.setUserId(userId);
      existing.setFriendId(friendId);
      existing.setStatus(Constants.FRIEND_PENDING);
      friendshipMapper.updateById(existing);
      pushService.push(friendId, "friend_request", java.util.Map.of("fromUserId", userId));
      return existing;
    }
    Friendship friendship = new Friendship();
    friendship.setUserId(userId);
    friendship.setFriendId(friendId);
    friendship.setStatus(Constants.FRIEND_PENDING);
    friendshipMapper.insert(friendship);
    pushService.push(friendId, "friend_request", java.util.Map.of("fromUserId", userId));
    return friendship;
  }

  public Friendship accept(Long userId, Long friendshipId) {
    Friendship friendship = getPendingForReceiver(userId, friendshipId);
    friendship.setStatus(Constants.FRIEND_ACCEPTED);
    friendshipMapper.updateById(friendship);
    pushService.push(
        friendship.getUserId(), "friend_accepted", java.util.Map.of("friendId", userId));
    return friendship;
  }

  public Friendship reject(Long userId, Long friendshipId) {
    Friendship friendship = getPendingForReceiver(userId, friendshipId);
    friendship.setStatus(Constants.FRIEND_REJECTED);
    friendshipMapper.updateById(friendship);
    return friendship;
  }

  public void delete(Long userId, Long friendshipId) {
    Friendship friendship = friendshipMapper.selectById(friendshipId);
    if (friendship == null
        || (!Objects.equals(friendship.getUserId(), userId)
            && !Objects.equals(friendship.getFriendId(), userId))) {
      throw new BusinessException("好友关系不存在");
    }
    friendshipMapper.deleteById(friendshipId);
  }

  public List<FriendVO> list(Long userId) {
    List<Friendship> friendships =
        friendshipMapper.selectList(
            Wrappers.<Friendship>lambdaQuery()
                .eq(Friendship::getStatus, Constants.FRIEND_ACCEPTED)
                .and(
                    w ->
                        w.eq(Friendship::getUserId, userId)
                            .or()
                            .eq(Friendship::getFriendId, userId))
                .orderByDesc(Friendship::getId));
    List<FriendVO> result = new ArrayList<>();
    for (Friendship friendship : friendships) {
      Long friendId =
          Objects.equals(friendship.getUserId(), userId)
              ? friendship.getFriendId()
              : friendship.getUserId();
      User friend = userMapper.selectById(friendId);
      if (friend == null) {
        continue;
      }
      result.add(toVO(friendship, friend));
    }
    return result;
  }

  /** 待处理的好友申请（收到的） */
  public List<FriendVO> pending(Long userId) {
    List<Friendship> friendships =
        friendshipMapper.selectList(
            Wrappers.<Friendship>lambdaQuery()
                .eq(Friendship::getFriendId, userId)
                .eq(Friendship::getStatus, Constants.FRIEND_PENDING)
                .orderByDesc(Friendship::getId));
    List<FriendVO> result = new ArrayList<>();
    for (Friendship friendship : friendships) {
      User applicant = userMapper.selectById(friendship.getUserId());
      if (applicant != null) {
        result.add(toVO(friendship, applicant));
      }
    }
    return result;
  }

  /** 我发出的好友申请（含待对方处理 / 已被拒绝），供申请方查看结果 */
  public List<FriendVO> sent(Long userId) {
    List<Friendship> friendships =
        friendshipMapper.selectList(
            Wrappers.<Friendship>lambdaQuery()
                .eq(Friendship::getUserId, userId)
                .in(
                    Friendship::getStatus,
                    List.of(Constants.FRIEND_PENDING, Constants.FRIEND_REJECTED))
                .orderByDesc(Friendship::getId));
    List<FriendVO> result = new ArrayList<>();
    for (Friendship friendship : friendships) {
      User target = userMapper.selectById(friendship.getFriendId());
      if (target != null) {
        result.add(toVO(friendship, target));
      }
    }
    return result;
  }

  public boolean areFriends(Long userId, Long otherUserId) {
    Friendship friendship = findBetween(userId, otherUserId);
    return friendship != null && Objects.equals(friendship.getStatus(), Constants.FRIEND_ACCEPTED);
  }

  public void requireFriend(Long userId, Long otherUserId) {
    if (!areFriends(userId, otherUserId)) {
      throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "需要先成为好友才能授权");
    }
  }

  private Friendship findBetween(Long userId, Long otherUserId) {
    return friendshipMapper.selectOne(
        Wrappers.<Friendship>lambdaQuery()
            .and(
                w ->
                    w.nested(
                            x ->
                                x.eq(Friendship::getUserId, userId)
                                    .eq(Friendship::getFriendId, otherUserId))
                        .or()
                        .nested(
                            x ->
                                x.eq(Friendship::getUserId, otherUserId)
                                    .eq(Friendship::getFriendId, userId)))
            .orderByDesc(Friendship::getId)
            .last("limit 1"));
  }

  private Friendship getPendingForReceiver(Long userId, Long friendshipId) {
    Friendship friendship = friendshipMapper.selectById(friendshipId);
    if (friendship == null || !Objects.equals(friendship.getFriendId(), userId)) {
      throw new BusinessException("好友申请不存在");
    }
    if (!Objects.equals(friendship.getStatus(), Constants.FRIEND_PENDING)) {
      throw new BusinessException("该申请已处理");
    }
    return friendship;
  }

  private FriendVO toVO(Friendship friendship, User user) {
    FriendVO vo = new FriendVO();
    vo.setFriendshipId(friendship.getId());
    vo.setFriendId(user.getId());
    vo.setNickname(user.getNickname());
    vo.setPhone(MaskUtil.maskPhone(user.getPhone()));
    vo.setAvatar(user.getAvatar());
    vo.setStatus(friendship.getStatus());
    vo.setCreateTime(friendship.getCreateTime());
    return vo;
  }
}
