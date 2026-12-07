package com.smartschedule.common;

/** 业务状态常量 */
public final class Constants {

  private Constants() {}

  // 待办状态
  public static final int TODO_PENDING = 0;
  public static final int TODO_DONE = 1;
  public static final int TODO_POSTPONED = 2;
  public static final int TODO_ABANDONED = 3;

  // 行程状态
  public static final int SCHEDULE_PENDING = 0;
  public static final int SCHEDULE_DONE = 2;
  public static final int SCHEDULE_CANCELED = 3;

  // 好友关系状态
  public static final int FRIEND_PENDING = 0;
  public static final int FRIEND_ACCEPTED = 1;
  public static final int FRIEND_REJECTED = 2;

  // 授权状态
  public static final int GRANT_ACTIVE = 0;
  public static final int GRANT_REVOKED = 1;
  public static final int GRANT_EXPIRED = 2;

  // 授权等级
  public static final int GRANT_LEVEL_BUSY = 1;
  public static final int GRANT_LEVEL_FULL = 2;

  // 分享状态
  public static final int SHARE_ACTIVE = 0;
  public static final int SHARE_INVALID = 1;
}
