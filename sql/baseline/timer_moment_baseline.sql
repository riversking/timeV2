-- timer_moment baseline schema (generated 2026-11-18)
-- Apply once to an empty database; do not edit.

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `moment` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `content` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '动态正文',
  `team_id` int NOT NULL DEFAULT '0' COMMENT '球队社区ID(nba-server teamId,0=未归属)',
  `like_count` int NOT NULL DEFAULT '0' COMMENT '点赞数(冗余)',
  `comment_count` int NOT NULL DEFAULT '0' COMMENT '评论数(冗余)',
  `share_count` int NOT NULL DEFAULT '0' COMMENT '分享数(冗余)',
  `user_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '发布人ID',
  `user_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '发布人名称(冗余)',
  `create_user` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_user` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '修改人',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `is_deleted` int NOT NULL DEFAULT '0' COMMENT '是否删除0.否1.是',
  `status` varchar(20) COLLATE utf8mb4_bin NOT NULL DEFAULT 'PUBLISHED' COMMENT 'PENDING_REVIEW/PUBLISHED/REJECTED/HIDDEN',
  `review_instance_id` varchar(64) COLLATE utf8mb4_bin DEFAULT NULL COMMENT 'approval-server 流程实例ID',
  `review_instance_no` varchar(64) COLLATE utf8mb4_bin DEFAULT NULL COMMENT 'approval-server 流程实例编号（结果查询用）',
  `review_round` int NOT NULL DEFAULT '1' COMMENT '审核轮次，驳回重提+1',
  `review_mode` tinyint NOT NULL DEFAULT '0' COMMENT '0-人工审核 1-规则自动通过',
  `risk_level` tinyint NOT NULL DEFAULT '0' COMMENT '0-未知 1-低 2-中 3-高',
  `submitted_at` datetime DEFAULT NULL COMMENT '提交审核时间',
  `reviewed_at` datetime DEFAULT NULL COMMENT '审核完成时间',
  `reject_reason` varchar(500) COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '驳回原因',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_review_instance` (`review_instance_id`),
  KEY `idx_user_id` (`user_id`) USING BTREE,
  KEY `idx_create_time` (`create_time`) USING BTREE,
  KEY `idx_team_id` (`team_id`,`is_deleted`,`id`),
  KEY `idx_status_created` (`status`,`create_time`),
  KEY `idx_author_status` (`user_id`,`status`,`create_time`),
  KEY `idx_team_status_id` (`team_id`,`status`,`id`)
) ENGINE=InnoDB AUTO_INCREMENT=26 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='用户动态表';

CREATE TABLE IF NOT EXISTS `moment_comment` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `moment_id` bigint unsigned NOT NULL COMMENT '动态ID',
  `user_id` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '评论人ID',
  `user_name` varchar(100) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '评论人名称(冗余)',
  `content` varchar(500) COLLATE utf8mb4_general_ci NOT NULL COMMENT '评论内容',
  `parent_id` bigint unsigned NOT NULL DEFAULT '0' COMMENT '父评论ID(0=一级评论)',
  `reply_to_user_id` varchar(50) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '被回复人ID',
  `reply_to_user_name` varchar(100) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '被回复人名称(冗余)',
  `create_user` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '创建人',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_user` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '修改人',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `is_deleted` int NOT NULL DEFAULT '0' COMMENT '是否删除0.否1.是',
  PRIMARY KEY (`id`),
  KEY `idx_moment` (`moment_id`,`is_deleted`,`id`),
  KEY `idx_moment_parent` (`moment_id`,`parent_id`,`is_deleted`,`id`)
) ENGINE=InnoDB AUTO_INCREMENT=15 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='动态评论表';

CREATE TABLE IF NOT EXISTS `moment_community_member` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `team_id` int NOT NULL COMMENT '球队ID(nba-server teamId)',
  `user_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '用户ID',
  `user_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '用户名称(冗余)',
  `create_user` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_user` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '修改人',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `is_deleted` int NOT NULL DEFAULT '0' COMMENT '是否删除0.否1.是',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_community_team_user` (`team_id`,`user_id`),
  KEY `idx_community_user` (`user_id`,`is_deleted`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='球队社区成员表';

CREATE TABLE IF NOT EXISTS `moment_image` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `moment_id` bigint unsigned NOT NULL COMMENT '所属动态ID',
  `url` varchar(1024) COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '图片URL',
  `sort` int NOT NULL DEFAULT '0' COMMENT '展示顺序(从0开始)',
  `create_user` varchar(50) COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_user` varchar(50) COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '修改人',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `is_deleted` int NOT NULL DEFAULT '0' COMMENT '是否删除0.否1.是',
  PRIMARY KEY (`id`),
  KEY `idx_moment_id` (`moment_id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='动态图片表';

CREATE TABLE IF NOT EXISTS `moment_like` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `moment_id` bigint unsigned NOT NULL COMMENT '动态ID',
  `user_id` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '点赞人ID',
  `user_name` varchar(100) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '点赞人名称(冗余)',
  `create_user` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '创建人',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_user` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '修改人',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `is_deleted` int NOT NULL DEFAULT '0' COMMENT '是否删除0.否1.是',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_moment_user` (`moment_id`,`user_id`),
  KEY `idx_user_id` (`user_id`,`is_deleted`)
) ENGINE=InnoDB AUTO_INCREMENT=11 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='动态点赞表';

CREATE TABLE IF NOT EXISTS `moment_outbox` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID（发送顺序）',
  `event_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '事件唯一ID',
  `schema_version` smallint NOT NULL DEFAULT '1' COMMENT '事件结构版本',
  `aggregate_type` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '聚合类型：MOMENT',
  `aggregate_id` bigint NOT NULL COMMENT '聚合ID：moment.id',
  `event_type` varchar(64) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '事件类型',
  `event_key` varchar(128) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '业务唯一键，防重复产生',
  `payload` json NOT NULL COMMENT '事件体',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '0-待发送 1-已发送 2-死信 3-发送中',
  `retry_count` int NOT NULL DEFAULT '0' COMMENT '重试次数',
  `next_retry_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下次重试时间',
  `last_error` varchar(500) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '' COMMENT '最近错误',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `sent_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_key` (`event_key`),
  KEY `idx_status_retry` (`status`,`next_retry_at`,`id`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='动态领域事件发件箱';

CREATE TABLE IF NOT EXISTS `moment_share` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `moment_id` bigint unsigned NOT NULL COMMENT '动态ID',
  `user_id` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '分享人ID',
  `user_name` varchar(100) COLLATE utf8mb4_general_ci NOT NULL DEFAULT '' COMMENT '分享人名称(冗余)',
  `create_user` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '创建人',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_user` varchar(50) COLLATE utf8mb4_general_ci NOT NULL COMMENT '修改人',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `is_deleted` int NOT NULL DEFAULT '0' COMMENT '是否删除0.否1.是',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_moment_user` (`moment_id`,`user_id`),
  KEY `idx_user_id` (`user_id`,`is_deleted`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='动态分享表';

CREATE TABLE IF NOT EXISTS `moment_user_follow` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `follower_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '关注人ID',
  `follower_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '关注人名称(冗余)',
  `followee_id` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '被关注人ID',
  `followee_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '被关注人名称(冗余)',
  `create_user` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_user` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '修改人',
  `update_time` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
  `is_deleted` int NOT NULL DEFAULT '0' COMMENT '是否删除0.否1.是',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_follow_pair` (`follower_id`,`followee_id`),
  KEY `idx_follow_followee` (`followee_id`,`is_deleted`),
  KEY `idx_follow_follower` (`follower_id`,`is_deleted`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='用户关注关系表';
