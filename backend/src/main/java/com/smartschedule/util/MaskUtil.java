package com.smartschedule.util;

/** 脱敏工具 */
public final class MaskUtil {

  private MaskUtil() {}

  public static String maskPhone(String phone) {
    if (phone == null || phone.length() < 7) {
      return phone;
    }
    return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
  }
}
