CREATE TABLE IF NOT EXISTS `draft_snapshot` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键',
  `season` int NOT NULL COMMENT '选秀年份（ESPN draft year）',
  `section` varchar(32) NOT NULL COMMENT '数据分区：meta/teams/rounds/prospects/news',
  `payload` mediumtext NOT NULL COMMENT '该分区的 JSON 快照',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_season_section` (`season`, `section`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='NBA选秀数据快照';