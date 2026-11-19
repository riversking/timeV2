-- 动态发布审核接入（timer_moment）
-- 执行一次；已有历史动态默认 PUBLISHED，新发布动态由代码显式置 PENDING_REVIEW

ALTER TABLE moment
  ADD COLUMN status varchar(20) NOT NULL DEFAULT 'PUBLISHED'
    COMMENT 'PENDING_REVIEW/PUBLISHED/REJECTED/HIDDEN',
  ADD COLUMN review_instance_id varchar(64) DEFAULT NULL
    COMMENT 'approval-server 流程实例ID',
  ADD COLUMN review_instance_no varchar(64) DEFAULT NULL
    COMMENT 'approval-server 流程实例编号（结果查询用）',
  ADD COLUMN review_round int NOT NULL DEFAULT 1
    COMMENT '审核轮次，驳回重提+1',
  ADD COLUMN review_mode tinyint NOT NULL DEFAULT 0
    COMMENT '0-人工审核 1-规则自动通过',
  ADD COLUMN risk_level tinyint NOT NULL DEFAULT 0
    COMMENT '0-未知 1-低 2-中 3-高',
  ADD COLUMN submitted_at datetime NULL COMMENT '提交审核时间',
  ADD COLUMN reviewed_at datetime NULL COMMENT '审核完成时间',
  ADD COLUMN reject_reason varchar(500) NOT NULL DEFAULT '' COMMENT '驳回原因',
  ADD UNIQUE KEY uk_review_instance (review_instance_id),
  ADD KEY idx_status_created (status, create_time),
  ADD KEY idx_author_status (user_id, status, create_time);

CREATE TABLE moment_outbox (
  id bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '自增ID（发送顺序）',
  event_id char(36) NOT NULL COMMENT '事件唯一ID',
  schema_version smallint NOT NULL DEFAULT 1 COMMENT '事件结构版本',
  aggregate_type varchar(32) NOT NULL COMMENT '聚合类型：MOMENT',
  aggregate_id bigint NOT NULL COMMENT '聚合ID：moment.id',
  event_type varchar(64) NOT NULL COMMENT '事件类型',
  event_key varchar(128) NOT NULL COMMENT '业务唯一键，防重复产生',
  payload json NOT NULL COMMENT '事件体',
  status tinyint NOT NULL DEFAULT 0 COMMENT '0-待发送 1-已发送 2-死信 3-发送中',
  retry_count int NOT NULL DEFAULT 0 COMMENT '重试次数',
  next_retry_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下次重试时间',
  last_error varchar(500) NOT NULL DEFAULT '' COMMENT '最近错误',
  created_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  sent_at datetime NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_event_key (event_key),
  KEY idx_status_retry (status, next_retry_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='动态领域事件发件箱';