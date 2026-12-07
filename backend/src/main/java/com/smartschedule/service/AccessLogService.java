package com.smartschedule.service;

import com.smartschedule.entity.AccessLog;
import com.smartschedule.mapper.AccessLogMapper;
import javax.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** 操作留痕：好友查看、跨应用读取、加入行程等 */
@Slf4j
@Service
public class AccessLogService {

  private final AccessLogMapper accessLogMapper;

  public AccessLogService(AccessLogMapper accessLogMapper) {
    this.accessLogMapper = accessLogMapper;
  }

  public void record(
      Long userId, Long visitorId, String action, String targetType, Long targetId, String detail) {
    try {
      AccessLog accessLog = new AccessLog();
      accessLog.setUserId(userId);
      accessLog.setVisitorId(visitorId);
      accessLog.setAction(action);
      accessLog.setTargetType(targetType);
      accessLog.setTargetId(targetId);
      accessLog.setDetail(detail);
      accessLog.setIp(currentIp());
      accessLogMapper.insert(accessLog);
    } catch (Exception e) {
      // 日志失败不影响主流程
      log.warn("记录访问日志失败: {}", e.getMessage());
    }
  }

  private String currentIp() {
    try {
      ServletRequestAttributes attributes =
          (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
      if (attributes == null) {
        return null;
      }
      HttpServletRequest request = attributes.getRequest();
      String forwarded = request.getHeader("X-Forwarded-For");
      if (StringUtils.hasText(forwarded)) {
        return forwarded.split(",")[0].trim();
      }
      return request.getRemoteAddr();
    } catch (Exception e) {
      return null;
    }
  }
}
