-- 2026-11-18 审批流程事件可靠投递：
-- 1) flow_event_outbox：事件先落库再由 Relay 投递 MQ，broker 抖动不再丢事件
-- 2) flow_event_dedup：消费成功后记录 eventId，重复投递幂等跳过

CREATE TABLE IF NOT EXISTS flow_event_outbox (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id      VARCHAR(64)  NOT NULL COMMENT '事件唯一ID（消息头 x-event-id）',
    event_type    VARCHAR(64)  NOT NULL COMMENT '事件类型',
    instance_id   BIGINT       NOT NULL COMMENT '流程实例ID',
    payload       MEDIUMTEXT   NOT NULL COMMENT '事件 JSON',
    status        TINYINT      NOT NULL DEFAULT 0 COMMENT '0待发送 1已发送 2放弃 3发送中',
    retry_count   INT          NOT NULL DEFAULT 0,
    next_retry_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_error    VARCHAR(500) NOT NULL DEFAULT '',
    sent_at       DATETIME     NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_status_retry (status, next_retry_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='流程事件发件箱';

CREATE TABLE IF NOT EXISTS flow_event_dedup (
    event_id    VARCHAR(64) NOT NULL PRIMARY KEY,
    instance_id BIGINT      NOT NULL DEFAULT 0,
    event_type  VARCHAR(64) NOT NULL DEFAULT '',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='流程事件消费去重';