-- 初始化数据：管理员账号 + 运营配置
USE `smart_schedule`;

INSERT INTO `user` (`phone`, `nickname`, `role`, `status`, `create_time`, `update_time`)
VALUES ('13800000000', '系统管理员', 1, 1, NOW(), NOW())
ON DUPLICATE KEY UPDATE `nickname` = VALUES(`nickname`);

INSERT INTO `sys_config` (`config_key`, `config_value`, `remark`, `create_time`, `update_time`)
VALUES ('ai.deepseek.api-key', '', 'DeepSeek API Key（也可通过环境变量注入）', NOW(), NOW()),
       ('ai.deepseek.model', 'deepseek-chat', '调用模型', NOW(), NOW()),
       ('map.amap.key', '', '高德地图 Web-API Key', NOW(), NOW()),
       ('push.quiet.default', '23:00-07:00', '默认免打扰时段', NOW(), NOW()),
       ('notice.content', '欢迎使用 AI 智能行程协同', '系统公告', NOW(), NOW())
ON DUPLICATE KEY UPDATE `remark` = VALUES(`remark`);
