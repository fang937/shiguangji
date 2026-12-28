package com.smartschedule.common;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import cn.dev33.satoken.exception.SaTokenException;
import javax.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/** 全局异常处理 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(BusinessException.class)
  public Result<Void> handleBusiness(BusinessException e) {
    log.warn("业务异常: {}", e.getMessage());
    return Result.fail(e.getCode(), e.getMessage());
  }

  @ExceptionHandler(NotLoginException.class)
  public Result<Void> handleNotLogin(NotLoginException e) {
    return Result.fail(ResultCode.UNAUTHORIZED.getCode(), "未登录或登录已过期");
  }

  @ExceptionHandler({NotRoleException.class, NotPermissionException.class})
  public Result<Void> handleForbidden(SaTokenException e) {
    return Result.fail(ResultCode.FORBIDDEN.getCode(), "无权限访问");
  }

  @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
  public Result<Void> handleValid(BindException e) {
    FieldError fieldError = e.getBindingResult().getFieldError();
    String message = fieldError == null ? "参数错误" : fieldError.getDefaultMessage();
    return Result.fail(ResultCode.BAD_REQUEST.getCode(), message);
  }

  @ExceptionHandler({ConstraintViolationException.class})
  public Result<Void> handleConstraint(ConstraintViolationException e) {
    return Result.fail(ResultCode.BAD_REQUEST.getCode(), e.getMessage());
  }

  @ExceptionHandler(MissingServletRequestParameterException.class)
  public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
    return Result.fail(ResultCode.BAD_REQUEST.getCode(), "缺少参数: " + e.getParameterName());
  }

  @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
  public Result<Void> handleMultipart(Exception e) {
    log.warn("文件上传请求异常: {}", e.getMessage());
    return Result.fail(ResultCode.BAD_REQUEST.getCode(), "未接收到上传文件，请重新选择文件后重试");
  }

  @ExceptionHandler(Exception.class)
  public Result<Void> handleException(Exception e) {
    log.error("系统异常", e);
    return Result.fail(ResultCode.ERROR.getCode(), "服务器内部错误");
  }
}
