package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.common.BusinessException;
import com.smartschedule.common.Constants;
import com.smartschedule.common.ResultCode;
import com.smartschedule.dto.ContactMatchRequest;
import com.smartschedule.entity.Friendship;
import com.smartschedule.entity.User;
import com.smartschedule.mapper.FriendshipMapper;
import com.smartschedule.mapper.UserMapper;
import com.smartschedule.util.MaskUtil;
import com.smartschedule.vo.ContactMatchVO;
import com.smartschedule.vo.FriendVO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 好友关系：申请 / 同意 / 拒绝 / 删除 / 通讯录匹配 / 搜索 / 列表 */
@Service
public class FriendService {

  private static final int MAX_CONTACTS_BATCH = 500;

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
    User me = userMapper.selectById(userId);
    String fromName =
        me != null && StringUtils.hasText(me.getNickname()) ? me.getNickname() : "用户" + userId;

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
      pushService.push(
          friendId,
          "friend_request",
          Map.of(
              "fromUserId",
              userId,
              "fromNickname",
              fromName,
              "friendshipId",
              existing.getId(),
              "message",
              "「" + fromName + "」申请添加你为好友"));
      return existing;
    }
    Friendship friendship = new Friendship();
    friendship.setUserId(userId);
    friendship.setFriendId(friendId);
    friendship.setStatus(Constants.FRIEND_PENDING);
    friendshipMapper.insert(friendship);
    pushService.push(
        friendId,
        "friend_request",
        Map.of(
            "fromUserId",
            userId,
            "fromNickname",
            fromName,
            "friendshipId",
            friendship.getId(),
            "message",
            "「" + fromName + "」申请添加你为好友"));
    return friendship;
  }

  /** 通过手机号发起好友申请（自动清洗 +86 / 空格 / 横杠） */
  public Friendship requestByPhone(Long userId, String phone) {
    String normalized = normalizePhone(phone);
    if (!StringUtils.hasText(normalized)) {
      throw new BusinessException("请输入正确的 11 位手机号");
    }
    User target =
        userMapper.selectOne(
            Wrappers.<User>lambdaQuery()
                .eq(User::getPhone, normalized)
                .eq(User::getStatus, 1)
                .last("limit 1"));
    if (target == null) {
      throw new BusinessException("该手机号尚未注册拾光集");
    }
    return request(userId, target.getId());
  }

  public Friendship accept(Long userId, Long friendshipId) {
    Friendship friendship = getPendingForReceiver(userId, friendshipId);
    friendship.setStatus(Constants.FRIEND_ACCEPTED);
    friendshipMapper.updateById(friendship);
    User me = userMapper.selectById(userId);
    String name =
        me != null && StringUtils.hasText(me.getNickname()) ? me.getNickname() : "用户" + userId;
    pushService.push(
        friendship.getUserId(),
        "friend_accepted",
        Map.of(
            "friendId",
            userId,
            "friendNickname",
            name,
            "message",
            "「" + name + "」已同意你的好友申请，现在可以互相授权查看忙闲了"));
    return friendship;
  }

  public Friendship reject(Long userId, Long friendshipId) {
    Friendship friendship = getPendingForReceiver(userId, friendshipId);
    friendship.setStatus(Constants.FRIEND_REJECTED);
    friendshipMapper.updateById(friendship);
    User me = userMapper.selectById(userId);
    String name =
        me != null && StringUtils.hasText(me.getNickname()) ? me.getNickname() : "用户" + userId;
    pushService.push(
        friendship.getUserId(),
        "friend_rejected",
        Map.of(
            "friendId",
            userId,
            "friendNickname",
            name,
            "message",
            "「" + name + "」暂未通过你的好友申请"));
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

  /**
   * 手机通讯录匹配好友：
   * 仅即时查询匹配，不在服务端持久化通讯录原文；返回已注册与未注册联系人及当前关系状态。
   */
  public List<ContactMatchVO> matchContacts(
      Long userId, List<ContactMatchRequest.ContactItem> contacts) {
    if (contacts == null || contacts.isEmpty()) {
      return List.of();
    }
    User me = userMapper.selectById(userId);
    String myPhone = me != null ? me.getPhone() : null;

    // 清洗并按归一化手机号去重，保留首次出现的通讯录姓名
    Map<String, String> phoneToName = new LinkedHashMap<>();
    for (ContactMatchRequest.ContactItem item : contacts) {
      if (phoneToName.size() >= MAX_CONTACTS_BATCH) {
        break;
      }
      if (item == null) {
        continue;
      }
      String normalized = normalizePhone(item.getPhone());
      if (!StringUtils.hasText(normalized) || Objects.equals(normalized, myPhone)) {
        continue;
      }
      String name = StringUtils.hasText(item.getName()) ? item.getName().trim() : normalized;
      phoneToName.putIfAbsent(normalized, name);
    }
    if (phoneToName.isEmpty()) {
      return List.of();
    }

    List<User> matchedUsers =
        userMapper.selectList(
            Wrappers.<User>lambdaQuery()
                .in(User::getPhone, phoneToName.keySet())
                .eq(User::getStatus, 1));
    Map<String, User> userByPhone = new HashMap<>();
    List<Long> matchedIds = new ArrayList<>();
    for (User u : matchedUsers) {
      if (!Objects.equals(u.getId(), userId)) {
        userByPhone.put(u.getPhone(), u);
        matchedIds.add(u.getId());
      }
    }

    // 一次查出当前用户与所有匹配用户之间的关系
    Map<Long, Friendship> relationByOther = loadRelations(userId, matchedIds);

    List<ContactMatchVO> result = new ArrayList<>();
    for (Map.Entry<String, String> entry : phoneToName.entrySet()) {
      String normalized = entry.getKey();
      String contactName = entry.getValue();
      User matched = userByPhone.get(normalized);

      ContactMatchVO vo = new ContactMatchVO();
      vo.setContactName(contactName);
      vo.setNormalizedPhone(normalized);
      vo.setPhone(MaskUtil.maskPhone(normalized));

      if (matched == null) {
        vo.setRegistered(false);
        vo.setRelationStatus("UNREGISTERED");
      } else {
        vo.setRegistered(true);
        vo.setUserId(matched.getId());
        vo.setNickname(matched.getNickname());
        vo.setAvatar(matched.getAvatar());
        Friendship rel = relationByOther.get(matched.getId());
        vo.setRelationStatus(resolveRelationStatus(userId, rel));
        if (rel != null) {
          vo.setFriendshipId(rel.getId());
        }
      }
      result.add(vo);
    }

    result.sort(Comparator.comparingInt(vo -> relationRank(vo.getRelationStatus())));
    return result;
  }

  /** 按 ID / 手机号 / 昵称搜索可添加的用户 */
  public List<ContactMatchVO> searchUsers(Long userId, String keyword) {
    String trimmed = keyword == null ? "" : keyword.trim();
    if (!StringUtils.hasText(trimmed)) {
      return List.of();
    }
    String normalizedPhone = normalizePhone(trimmed);
    Long exactId = null;
    if (trimmed.matches("^\\d{1,18}$") && !StringUtils.hasText(normalizedPhone)) {
      try {
        exactId = Long.parseLong(trimmed);
      } catch (NumberFormatException ignored) {
        // ignore
      }
    }
    Long finalExactId = exactId;
    List<User> users =
        userMapper.selectList(
            Wrappers.<User>lambdaQuery()
                .ne(User::getId, userId)
                .eq(User::getStatus, 1)
                .and(
                    w -> {
                      if (finalExactId != null) {
                        w.eq(User::getId, finalExactId)
                            .or()
                            .like(User::getPhone, trimmed)
                            .or()
                            .like(User::getNickname, trimmed);
                      } else if (StringUtils.hasText(normalizedPhone)) {
                        w.eq(User::getPhone, normalizedPhone)
                            .or()
                            .like(User::getNickname, trimmed);
                      } else {
                        w.like(User::getPhone, trimmed).or().like(User::getNickname, trimmed);
                      }
                    })
                .last("limit 20"));
    if (users.isEmpty()) {
      return List.of();
    }
    List<Long> ids = users.stream().map(User::getId).toList();
    Map<Long, Friendship> relations = loadRelations(userId, ids);
    List<ContactMatchVO> result = new ArrayList<>();
    for (User u : users) {
      ContactMatchVO vo = new ContactMatchVO();
      vo.setContactName(u.getNickname());
      vo.setPhone(MaskUtil.maskPhone(u.getPhone()));
      vo.setNormalizedPhone(u.getPhone());
      vo.setRegistered(true);
      vo.setUserId(u.getId());
      vo.setNickname(u.getNickname());
      vo.setAvatar(u.getAvatar());
      Friendship rel = relations.get(u.getId());
      vo.setRelationStatus(resolveRelationStatus(userId, rel));
      if (rel != null) {
        vo.setFriendshipId(rel.getId());
      }
      result.add(vo);
    }
    return result;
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

  private Map<Long, Friendship> loadRelations(Long userId, List<Long> otherIds) {
    Map<Long, Friendship> map = new HashMap<>();
    if (otherIds == null || otherIds.isEmpty()) {
      return map;
    }
    List<Friendship> list =
        friendshipMapper.selectList(
            Wrappers.<Friendship>lambdaQuery()
                .and(
                    w ->
                        w.nested(
                                x ->
                                    x.eq(Friendship::getUserId, userId)
                                        .in(Friendship::getFriendId, otherIds))
                            .or()
                            .nested(
                                x ->
                                    x.eq(Friendship::getFriendId, userId)
                                        .in(Friendship::getUserId, otherIds)))
                .orderByDesc(Friendship::getId));
    for (Friendship f : list) {
      Long otherId = Objects.equals(f.getUserId(), userId) ? f.getFriendId() : f.getUserId();
      map.putIfAbsent(otherId, f);
    }
    return map;
  }

  private String resolveRelationStatus(Long userId, Friendship rel) {
    if (rel == null || Objects.equals(rel.getStatus(), Constants.FRIEND_REJECTED)) {
      return "NONE";
    }
    if (Objects.equals(rel.getStatus(), Constants.FRIEND_ACCEPTED)) {
      return "FRIEND";
    }
    if (Objects.equals(rel.getStatus(), Constants.FRIEND_PENDING)) {
      return Objects.equals(rel.getUserId(), userId) ? "PENDING_SENT" : "PENDING_RECEIVED";
    }
    return "NONE";
  }

  private int relationRank(String status) {
    return switch (status) {
      case "PENDING_RECEIVED" -> 0;
      case "NONE" -> 1;
      case "PENDING_SENT" -> 2;
      case "FRIEND" -> 3;
      default -> 4;
    };
  }

  /** 清洗手机号：剥离非数字及 +86 / 86 / 0086 前缀，仅保留合法 11 位中国大陆手机号 */
  public static String normalizePhone(String raw) {
    if (!StringUtils.hasText(raw)) {
      return null;
    }
    String digits = raw.replaceAll("\\D", "");
    if (digits.startsWith("0086") && digits.length() == 15) {
      digits = digits.substring(4);
    } else if (digits.startsWith("86") && digits.length() == 13) {
      digits = digits.substring(2);
    }
    return digits.matches("^1[3-9]\\d{9}$") ? digits : null;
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
