package com.smartschedule.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 启动时确保增量表结构存在，避免已有数据库升级时缺失新表 */
@Slf4j
@Component
public class SchemaInitializer implements ApplicationRunner {

  private final JdbcTemplate jdbcTemplate;

  public SchemaInitializer(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public void run(ApplicationArguments args) {
    try {
      jdbcTemplate.execute(
          """
          CREATE TABLE IF NOT EXISTS `push_message` (
              `id`           BIGINT AUTO_INCREMENT PRIMARY KEY,
              `user_id`      BIGINT       NOT NULL COMMENT '接收者用户ID',
              `sender_id`    BIGINT       DEFAULT NULL COMMENT '发送者用户ID',
              `type`         VARCHAR(32)  NOT NULL COMMENT '消息类型',
              `title`        VARCHAR(120) NOT NULL COMMENT '消息标题',
              `content`      VARCHAR(500) NOT NULL COMMENT '消息正文',
              `payload`      TEXT         DEFAULT NULL COMMENT '结构化JSON负载',
              `is_read`      TINYINT      NOT NULL DEFAULT 0 COMMENT '0未读 1已读',
              `read_time`    DATETIME     DEFAULT NULL COMMENT '已读时间',
              `push_channel` VARCHAR(64)  DEFAULT NULL COMMENT '投递渠道',
              `create_time`  DATETIME     DEFAULT NULL,
              `update_time`  DATETIME     DEFAULT NULL,
              `deleted`      TINYINT      NOT NULL DEFAULT 0,
              KEY `idx_user_read_time` (`user_id`, `is_read`, `create_time`),
              KEY `idx_user_type` (`user_id`, `type`)
          ) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '推送消息与通知中心'
          """);
      log.info("增量表 push_message 校验完成");
    } catch (Exception e) {
      log.warn("检查 push_message 表失败: {}", e.getMessage());
    }
  }
}
