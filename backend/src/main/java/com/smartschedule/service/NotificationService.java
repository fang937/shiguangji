package com.smartschedule.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smartschedule.dto.NotificationLogRequest;
import com.smartschedule.entity.AccessLog;
import com.smartschedule.mapper.AccessLogMapper;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** 跨应用通知读取留痕：只记录“读过哪个应用的通知”，不落原文全文，用户可自查与一键清空。 */
@Service
public class NotificationService {

  /** 日志仅展示最近 N 条，避免一次性拉取过多 */
  private static final int MAX_RECORDS = 100;

  private static final int SNIPPET_LIMIT = 60;

  private final AccessLogMapper accessLogMapper;

  public NotificationService(AccessLogMapper accessLogMapper) {
    this.accessLogMapper = accessLogMapper;
  }

  public AccessLog record(Long userId, NotificationLogRequest request) {
    AccessLog log = new AccessLog();
    log.setUserId(userId);
    log.setVisitorId(userId);
    log.setAction("notification_read");
    log.setTargetType("app");
    log.setDetail(buildDetail(request));
    accessLogMapper.insert(log);
    return log;
  }

  public List<AccessLog> records(Long userId, Integer limit) {
    int size = limit == null || limit <= 0 ? 30 : Math.min(limit, MAX_RECORDS);
    return accessLogMapper.selectList(
        Wrappers.<AccessLog>lambdaQuery()
            .eq(AccessLog::getUserId, userId)
            .eq(AccessLog::getAction, "notification_read")
            .orderByDesc(AccessLog::getId)
            .last("limit " + size));
  }

  /** 一键清空历史抓取记录（仅本人的通知读取日志） */
  public int clear(Long userId) {
    return accessLogMapper.delete(
        Wrappers.<AccessLog>lambdaQuery()
            .eq(AccessLog::getUserId, userId)
            .eq(AccessLog::getAction, "notification_read"));
  }

  private String buildDetail(NotificationLogRequest request) {
    StringBuilder sb = new StringBuilder();
    sb.append(
        StringUtils.hasText(request.getAppName())
            ? request.getAppName()
            : request.getPackageName());
    if (StringUtils.hasText(request.getTitle())) {
      sb.append("｜").append(request.getTitle());
    }
    if (StringUtils.hasText(request.getSnippet())) {
      String snippet = request.getSnippet().replaceAll("\\s+", " ").trim();
      if (snippet.length() > SNIPPET_LIMIT) {
        snippet = snippet.substring(0, SNIPPET_LIMIT) + "…";
      }
      sb.append("｜").append(snippet);
    }
    String detail = sb.toString();
    return detail.length() > 480 ? detail.substring(0, 480) : detail;
  }
}
