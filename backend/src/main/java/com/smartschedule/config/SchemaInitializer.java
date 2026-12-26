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
    try {
      jdbcTemplate.execute(
          """
          CREATE TABLE IF NOT EXISTS `app_release` (
              `id`                         BIGINT AUTO_INCREMENT PRIMARY KEY,
              `platform`                   VARCHAR(16)  NOT NULL DEFAULT 'android' COMMENT '平台 android/ios',
              `version_name`               VARCHAR(32)  NOT NULL COMMENT '展示版本号',
              `version_code`               INT          NOT NULL COMMENT '递增整数版本码',
              `pkg_type`                   VARCHAR(16)  NOT NULL DEFAULT 'wgt' COMMENT 'wgt热更新 / apk整包',
              `download_url`               VARCHAR(512) NOT NULL COMMENT '下载地址',
              `file_size`                  BIGINT       NOT NULL DEFAULT 0 COMMENT '文件大小(字节)',
              `sha256`                     VARCHAR(64)  DEFAULT NULL COMMENT '安装包SHA-256校验值',
              `release_notes`              TEXT         DEFAULT NULL COMMENT '更新说明',
              `force_update`               TINYINT      NOT NULL DEFAULT 0 COMMENT '1强制更新 0可选更新',
              `min_supported_version_code` INT          NOT NULL DEFAULT 0 COMMENT '低于此版本强制更新',
              `status`                     TINYINT      NOT NULL DEFAULT 1 COMMENT '1已发布 0已下架',
              `publisher_id`               BIGINT       DEFAULT NULL COMMENT '发布管理员ID',
              `create_time`                DATETIME     DEFAULT NULL,
              `update_time`                DATETIME     DEFAULT NULL,
              `deleted`                    TINYINT      NOT NULL DEFAULT 0,
              KEY `idx_platform_status_code` (`platform`, `status`, `version_code`)
          ) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'APP 版本发布与自动更新表'
          """);
      log.info("增量表 app_release 校验完成");
    } catch (Exception e) {
      log.warn("检查 app_release 表失败: {}", e.getMessage());
    }
    try {
      Integer colCnt =
          jdbcTemplate.queryForObject(
              """
              SELECT COUNT(*) FROM information_schema.COLUMNS
              WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'password_hash'
              """,
              Integer.class);
      if (colCnt == null || colCnt == 0) {
        jdbcTemplate.execute(
            "ALTER TABLE `user` ADD COLUMN `password_hash` VARCHAR(128) DEFAULT NULL COMMENT '登录密码哈希' AFTER `avatar`");
        log.info("已为 user 表新增 password_hash 字段");
      }
    } catch (Exception e) {
      log.warn("检查 user.password_hash 字段失败: {}", e.getMessage());
    }
  }
}
