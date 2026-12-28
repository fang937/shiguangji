-- ============================================================
-- AI智能行程协同 后端数据库脚本（MySQL 8.0）
-- 说明：敏感备注云端留空，仅存于手机本地 SQLite
-- ============================================================
CREATE DATABASE IF NOT EXISTS `smart_schedule`
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE `smart_schedule`;

-- 用户表
DROP TABLE IF EXISTS `user`;
CREATE TABLE `user`
(
    `id`              BIGINT AUTO_INCREMENT PRIMARY KEY,
    `phone`           VARCHAR(20)  NOT NULL COMMENT '手机号',
    `password_hash`   VARCHAR(128) DEFAULT NULL COMMENT 'PBKDF2 密码哈希（支持密码登录与记住密码）',
    `nickname`        VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    `avatar`          VARCHAR(255) DEFAULT NULL COMMENT '头像',
    `role`            TINYINT      NOT NULL DEFAULT 0 COMMENT '0普通用户 1管理员',
    `status`          TINYINT      NOT NULL DEFAULT 1 COMMENT '1正常 0禁用',
    `push_cid`        VARCHAR(128) DEFAULT NULL COMMENT 'UniPush客户端标识',
    `quiet_start`         TIME         DEFAULT NULL COMMENT '免打扰开始',
    `quiet_end`           TIME         DEFAULT NULL COMMENT '免打扰结束',
    `quiet_mode`          VARCHAR(24)  DEFAULT 'daily' COMMENT '免打扰模式 daily/single_day/multi_day_continuous/multi_day_daily',
    `quiet_start_date`    DATE         DEFAULT NULL COMMENT '免打扰开始日期',
    `quiet_end_date`      DATE         DEFAULT NULL COMMENT '免打扰结束日期',
    `semester_start_date` DATE         DEFAULT NULL COMMENT '当前学期第一周周一日期',
    `last_login_time`     DATETIME     DEFAULT NULL,
    `create_time`     DATETIME     DEFAULT NULL,
    `update_time`     DATETIME     DEFAULT NULL,
    `deleted`         TINYINT      NOT NULL DEFAULT 0,
    UNIQUE KEY `uk_phone` (`phone`)
) ENGINE = InnoDB COMMENT ='用户表';

-- 待办任务表
DROP TABLE IF EXISTS `todo`;
CREATE TABLE `todo`
(
    `id`               BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id`          BIGINT       NOT NULL,
    `title`            VARCHAR(200) NOT NULL COMMENT '标题',
    `description`      TEXT         DEFAULT NULL COMMENT '描述（非敏感）',
    `location`         VARCHAR(255) DEFAULT NULL COMMENT '地点',
    `longitude`        DECIMAL(10, 6) DEFAULT NULL,
    `latitude`         DECIMAL(10, 6) DEFAULT NULL,
    `start_time`       DATETIME     DEFAULT NULL COMMENT '开始时间',
    `deadline`         DATETIME     DEFAULT NULL COMMENT '截止时间',
    `tag`              VARCHAR(20)  DEFAULT NULL COMMENT '学习/生活/工作/出行',
    `priority`         TINYINT      NOT NULL DEFAULT 1 COMMENT '1低 2中 3高',
    `status`           TINYINT      NOT NULL DEFAULT 0 COMMENT '0待办 1完成 2延期 3放弃',
    `confidence`       TINYINT      NOT NULL DEFAULT 1 COMMENT '1高置信 2低置信',
    `source`           TINYINT      NOT NULL DEFAULT 2 COMMENT '1通知抓取 2手动 3语音 4链接复制',
    `hash_fingerprint` VARCHAR(64)  DEFAULT NULL COMMENT '去重指纹',
    `rrule`            VARCHAR(128) DEFAULT NULL COMMENT '周期规则',
    `parent_id`        BIGINT       DEFAULT NULL COMMENT '周期任务父ID',
    `completed_time`   DATETIME     DEFAULT NULL,
    `create_time`      DATETIME     DEFAULT NULL,
    `update_time`      DATETIME     DEFAULT NULL,
    `deleted`          TINYINT      NOT NULL DEFAULT 0,
    KEY `idx_user_status` (`user_id`, `status`),
    KEY `idx_fingerprint` (`user_id`, `hash_fingerprint`)
) ENGINE = InnoDB COMMENT ='待办任务表';

-- 行程表
DROP TABLE IF EXISTS `schedule`;
CREATE TABLE `schedule`
(
    `id`                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id`               BIGINT       NOT NULL,
    `title`                 VARCHAR(200) NOT NULL,
    `location`              VARCHAR(255) DEFAULT NULL,
    `longitude`             DECIMAL(10, 6) DEFAULT NULL,
    `latitude`              DECIMAL(10, 6) DEFAULT NULL,
    `start_time`            DATETIME     NOT NULL,
    `end_time`              DATETIME     NOT NULL,
    `hard_constraint`       TINYINT      NOT NULL DEFAULT 0 COMMENT '1硬约束不可改动 0软约束',
    `status`                TINYINT      NOT NULL DEFAULT 0 COMMENT '0待开始 1进行中 2已完成 3已取消',
    `source_todo_id`        BIGINT       DEFAULT NULL,
    `source`                TINYINT      NOT NULL DEFAULT 1 COMMENT '1AI排程 2手动 3链接复制 4系统日历',
    `remark`                VARCHAR(500) DEFAULT NULL COMMENT '云端仅存非敏感备注',
    `remark_local_only`     TINYINT      NOT NULL DEFAULT 0 COMMENT '1敏感备注仅本机保存，云端留空',
    `remind_offset_minutes` INT          NOT NULL DEFAULT 15,
    `remind_time`           DATETIME     DEFAULT NULL,
    `reminded`              TINYINT      NOT NULL DEFAULT 0,
    `create_time`           DATETIME     DEFAULT NULL,
    `update_time`           DATETIME     DEFAULT NULL,
    `deleted`               TINYINT      NOT NULL DEFAULT 0,
    KEY `idx_user_time` (`user_id`, `start_time`),
    KEY `idx_remind` (`reminded`, `remind_time`)
) ENGINE = InnoDB COMMENT ='行程表';

-- 好友关系表
DROP TABLE IF EXISTS `friendship`;
CREATE TABLE `friendship`
(
    `id`          BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id`     BIGINT   NOT NULL COMMENT '发起方',
    `friend_id`   BIGINT   NOT NULL COMMENT '接收方',
    `status`      TINYINT  NOT NULL DEFAULT 0 COMMENT '0待确认 1已同意 2已拒绝',
    `create_time` DATETIME DEFAULT NULL,
    `update_time` DATETIME DEFAULT NULL,
    `deleted`     TINYINT  NOT NULL DEFAULT 0,
    UNIQUE KEY `uk_pair` (`user_id`, `friend_id`),
    KEY `idx_friend` (`friend_id`)
) ENGINE = InnoDB COMMENT ='好友关系表';

-- 授权记录表
DROP TABLE IF EXISTS `grant_record`;
CREATE TABLE `grant_record`
(
    `id`          BIGINT AUTO_INCREMENT PRIMARY KEY,
    `grantor_id`  BIGINT   NOT NULL COMMENT '授权人（行程所有者）',
    `grantee_id`  BIGINT   NOT NULL COMMENT '被授权人',
    `level`       TINYINT  NOT NULL DEFAULT 1 COMMENT '1忙闲掩码 2完整行程',
    `allow_remark` TINYINT NOT NULL DEFAULT 0 COMMENT '1允许查看敏感备注',
    `expire_time` DATETIME DEFAULT NULL COMMENT '临时共享到期时间，空为长期',
    `status`      TINYINT  NOT NULL DEFAULT 0 COMMENT '0生效 1已撤回 2已过期',
    `create_time` DATETIME DEFAULT NULL,
    `update_time` DATETIME DEFAULT NULL,
    `deleted`     TINYINT  NOT NULL DEFAULT 0,
    KEY `idx_pair` (`grantor_id`, `grantee_id`, `status`)
) ENGINE = InnoDB COMMENT ='授权记录表';

-- 访问操作日志表
DROP TABLE IF EXISTS `access_log`;
CREATE TABLE `access_log`
(
    `id`          BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id`     BIGINT       NOT NULL COMMENT '被访问者',
    `visitor_id`  BIGINT       DEFAULT NULL COMMENT '访问者',
    `action`      VARCHAR(32)  NOT NULL COMMENT 'read_busy/read_detail/read_remark/copy_schedule/notification_read',
    `target_type` VARCHAR(32)  DEFAULT NULL,
    `target_id`   BIGINT       DEFAULT NULL,
    `detail`      VARCHAR(500) DEFAULT NULL,
    `ip`          VARCHAR(64)  DEFAULT NULL,
    `create_time` DATETIME     DEFAULT NULL,
    KEY `idx_user_time` (`user_id`, `create_time`),
    KEY `idx_visitor` (`visitor_id`)
) ENGINE = InnoDB COMMENT ='访问操作日志表';

-- 行程分享记录表
DROP TABLE IF EXISTS `share_record`;
CREATE TABLE `share_record`
(
    `id`           BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id`      BIGINT      NOT NULL COMMENT '分享人',
    `schedule_id`  BIGINT      NOT NULL,
    `share_code`   VARCHAR(32) NOT NULL,
    `level`        TINYINT     NOT NULL DEFAULT 1 COMMENT '1忙闲 2完整',
    `allow_remark` TINYINT     NOT NULL DEFAULT 0,
    `expire_time`  DATETIME    DEFAULT NULL,
    `used_count`   INT         NOT NULL DEFAULT 0,
    `status`       TINYINT     NOT NULL DEFAULT 0 COMMENT '0有效 1失效',
    `create_time`  DATETIME    DEFAULT NULL,
    `update_time`  DATETIME    DEFAULT NULL,
    `deleted`      TINYINT     NOT NULL DEFAULT 0,
    UNIQUE KEY `uk_code` (`share_code`),
    KEY `idx_schedule` (`schedule_id`)
) ENGINE = InnoDB COMMENT ='行程分享记录表';

-- 系统配置表（运营配置）
DROP TABLE IF EXISTS `sys_config`;
CREATE TABLE `sys_config`
(
    `id`           BIGINT AUTO_INCREMENT PRIMARY KEY,
    `config_key`   VARCHAR(64) NOT NULL,
    `config_value` TEXT        DEFAULT NULL,
    `remark`       VARCHAR(255) DEFAULT NULL,
    `create_time`  DATETIME    DEFAULT NULL,
    `update_time`  DATETIME    DEFAULT NULL,
    `deleted`      TINYINT     NOT NULL DEFAULT 0,
    UNIQUE KEY `uk_key` (`config_key`)
) ENGINE = InnoDB COMMENT ='系统配置表';


-- 推送消息与通知中心表
DROP TABLE IF EXISTS `push_message`;
CREATE TABLE `push_message`
(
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
) ENGINE = InnoDB COMMENT ='推送消息与通知中心';

CREATE TABLE IF NOT EXISTS `app_release`
(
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
) ENGINE = InnoDB COMMENT ='APP 版本发布与自动更新表';

-- 超级课程表周课程表
CREATE TABLE IF NOT EXISTS `course_item`
(
    `id`           BIGINT AUTO_INCREMENT PRIMARY KEY,
    `user_id`      BIGINT       NOT NULL COMMENT '所属用户ID',
    `course_name`  VARCHAR(120) NOT NULL COMMENT '课程名称',
    `teacher`      VARCHAR(64)  DEFAULT NULL COMMENT '授课教师',
    `location`     VARCHAR(120) DEFAULT NULL COMMENT '教室地点',
    `day_of_week`  TINYINT      NOT NULL COMMENT '星期1-7',
    `start_period` TINYINT      NOT NULL COMMENT '开始节次1-12',
    `end_period`   TINYINT      NOT NULL COMMENT '结束节次1-12',
    `start_week`   TINYINT      NOT NULL DEFAULT 1 COMMENT '起始周',
    `end_week`     TINYINT      NOT NULL DEFAULT 16 COMMENT '结束周',
    `week_parity`  TINYINT      NOT NULL DEFAULT 0 COMMENT '0每周 1单周 2双周',
    `color`        VARCHAR(16)  DEFAULT NULL COMMENT '课表卡片配色',
    `source`       VARCHAR(24)  NOT NULL DEFAULT 'manual' COMMENT '来源 manual/ppocr/text',
    `remark`       VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `create_time`  DATETIME     DEFAULT NULL,
    `update_time`  DATETIME     DEFAULT NULL,
    `deleted`      TINYINT      NOT NULL DEFAULT 0,
    KEY `idx_user_day` (`user_id`, `day_of_week`, `start_period`)
) ENGINE = InnoDB COMMENT ='超级课程表周课程表';
