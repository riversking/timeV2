-- timer_ai schema v1
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `ai_conversation` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` varchar(64) COLLATE utf8mb4_bin NOT NULL COMMENT '用户ID',
  `realm` varchar(16) COLLATE utf8mb4_bin NOT NULL DEFAULT 'portal' COMMENT '会话域',
  `title` varchar(120) COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '会话标题',
  `model` varchar(64) COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '模型',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1 正常',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` int NOT NULL DEFAULT '0' COMMENT '是否删除0.否1.是',
  PRIMARY KEY (`id`),
  KEY `idx_user_update` (`user_id`, `is_deleted`, `update_time`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='AI 会话';

CREATE TABLE IF NOT EXISTS `ai_message` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `conversation_id` bigint unsigned NOT NULL COMMENT '会话ID',
  `role` varchar(16) COLLATE utf8mb4_bin NOT NULL COMMENT '角色：user/assistant/system/tool',
  `content` mediumtext COLLATE utf8mb4_bin COMMENT '消息内容',
  `token_in` int NOT NULL DEFAULT '0' COMMENT '输入token',
  `token_out` int NOT NULL DEFAULT '0' COMMENT '输出token',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态：1 成功 2 失败',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` int NOT NULL DEFAULT '0' COMMENT '是否删除0.否1.是',
  PRIMARY KEY (`id`),
  KEY `idx_conversation` (`conversation_id`, `is_deleted`, `id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='AI 消息';

CREATE TABLE IF NOT EXISTS `ai_usage_daily` (
  `user_id` varchar(64) COLLATE utf8mb4_bin NOT NULL COMMENT '用户ID',
  `stat_date` date NOT NULL COMMENT '统计日期',
  `requests` int NOT NULL DEFAULT '0' COMMENT '请求次数',
  `tokens_in` bigint NOT NULL DEFAULT '0' COMMENT '输入token合计',
  `tokens_out` bigint NOT NULL DEFAULT '0' COMMENT '输出token合计',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`user_id`, `stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='AI 每日用量';