CREATE TABLE IF NOT EXISTS `timer_chat_read_cursor` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` varchar(64) COLLATE utf8mb4_bin NOT NULL COMMENT '用户ID',
  `chat_type` varchar(16) COLLATE utf8mb4_bin NOT NULL COMMENT '会话类型：private/group',
  `target_id` varchar(64) COLLATE utf8mb4_bin NOT NULL COMMENT '会话对象ID（好友ID或群组ID）',
  `last_read_message_id` bigint NOT NULL DEFAULT 0 COMMENT '最后已读消息ID',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_chat_target` (`user_id`, `chat_type`, `target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='聊天已读游标';
