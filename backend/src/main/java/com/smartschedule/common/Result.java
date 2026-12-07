package com.smartschedule.common;

import java.io.Serializable;
import lombok.Data;

/** 统一响应结构 */
@Data
public class Result<T> implements Serializable {

  private Integer code;
  private String message;
  private T data;
  private Long timestamp;

  public static <T> Result<T> ok() {
    return build(ResultCode.SUCCESS.getCode(), "success", null);
  }

  public static <T> Result<T> ok(T data) {
    return build(ResultCode.SUCCESS.getCode(), "success", data);
  }

  public static <T> Result<T> ok(T data, String message) {
    return build(ResultCode.SUCCESS.getCode(), message, data);
  }

  public static <T> Result<T> fail(String message) {
    return build(ResultCode.ERROR.getCode(), message, null);
  }

  public static <T> Result<T> fail(int code, String message) {
    return build(code, message, null);
  }

  public static <T> Result<T> build(int code, String message, T data) {
    Result<T> result = new Result<>();
    result.setCode(code);
    result.setMessage(message);
    result.setData(data);
    result.setTimestamp(System.currentTimeMillis());
    return result;
  }
}
