package com.smartschedule.common;

import lombok.Getter;

/** 业务异常 */
@Getter
public class BusinessException extends RuntimeException {

  private final int code;

  public BusinessException(String message) {
    super(message);
    this.code = ResultCode.BAD_REQUEST.getCode();
  }

  public BusinessException(int code, String message) {
    super(message);
    this.code = code;
  }
}
