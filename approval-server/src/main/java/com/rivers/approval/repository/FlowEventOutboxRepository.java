package com.rivers.approval.repository;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * 流程事件发件箱：与业务写入同库落盘，Relay 异步投递 RabbitMQ。
 * 消费端用 flow_event_dedup 做幂等（成功处理后才标记）。
 */
@Repository
@Slf4j
public class FlowEventOutboxRepository {

    private static final String INSERT = """
            INSERT INTO flow_event_outbox
              (event_id, event_type, instance_id, payload, status, retry_count, next_retry_at)
            VALUES (:eventId, :eventType, :instanceId, :payload, 0, 0, NOW())
            """;

    private static final String CLAIM = """
            SELECT id, event_id, event_type, payload, retry_count FROM flow_event_outbox
            WHERE status = 0 AND next_retry_at <= NOW()
            ORDER BY id LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """;

    private final DatabaseClient databaseClient;

    public FlowEventOutboxRepository(DatabaseClient databaseClient) {
        this.databaseClient = databaseClient;
    }

    public Mono<Void> append(String eventId, String eventType, long instanceId, String payload) {
        return databaseClient.sql(INSERT)
                .bind("eventId", eventId)
                .bind("eventType", eventType)
                .bind("instanceId", instanceId)
                .bind("payload", payload)
                .fetch().rowsUpdated()
                .onErrorResume(DuplicateKeyException.class, e -> {
                    log.info("[approval-outbox] 事件已存在 eventId={}", eventId);
                    return Mono.just(0L);
                })
                .then();
    }

    /** 必须在事务内调用：锁行并标记发送中，事务提交后行锁释放 */
    public Mono<List<OutboxRow>> claim(int limit) {
        return databaseClient.sql(CLAIM)
                .bind("limit", limit)
                .map((row, meta) -> new OutboxRow(
                        row.get("id", Long.class),
                        row.get("event_id", String.class),
                        row.get("event_type", String.class),
                        row.get("payload", String.class),
                        row.get("retry_count", Integer.class)))
                .all()
                .collectList()
                .flatMap(rows -> rows.isEmpty() ? Mono.just(rows)
                        : markSending(rows.stream().map(OutboxRow::id).toList()).thenReturn(rows));
    }

    private Mono<Long> markSending(List<Long> ids) {
        String placeholders = IntStream.range(0, ids.size())
                .mapToObj(index -> ":id" + index)
                .collect(Collectors.joining(","));
        var spec = databaseClient.sql("""
                UPDATE flow_event_outbox SET status = 3
                WHERE status = 0 AND id IN (%s)
                """.formatted(placeholders));
        for (int i = 0; i < ids.size(); i++) {
            spec = spec.bind("id" + i, ids.get(i));
        }
        return spec.fetch().rowsUpdated();
    }

    public Mono<Long> markSent(long id) {
        return databaseClient.sql("""
                UPDATE flow_event_outbox SET status = 1, sent_at = NOW()
                WHERE id = :id AND status = 3
                """).bind("id", id).fetch().rowsUpdated();
    }

    public Mono<Long> markRetry(long id, int retryCount, String error, LocalDateTime nextRetryAt) {
        int status = retryCount >= 10 ? 2 : 0;
        return databaseClient.sql("""
                UPDATE flow_event_outbox
                SET status = :status, retry_count = :retryCount,
                    last_error = :error, next_retry_at = :nextRetryAt
                WHERE id = :id AND status = 3
                """)
                .bind("status", status)
                .bind("retryCount", retryCount)
                .bind("error", truncate(error))
                .bind("nextRetryAt", nextRetryAt)
                .bind("id", id)
                .fetch().rowsUpdated();
    }

    /** 进程在“标记发送中”后崩溃的回收：超时未完成的发送中行重新入队 */
    public Mono<Long> reclaimStaleSending(int staleMinutes) {
        return databaseClient.sql("""
                UPDATE flow_event_outbox
                SET status = 0, next_retry_at = NOW(), last_error = '发送超时，重新入队'
                WHERE status = 3 AND update_time < (NOW() - INTERVAL :minutes MINUTE)
                """)
                .bind("minutes", staleMinutes)
                .fetch().rowsUpdated();
    }

    public Mono<Long> cleanup(LocalDateTime before) {
        return databaseClient.sql("""
                DELETE FROM flow_event_outbox
                WHERE status = 1 AND sent_at < :before
                LIMIT 1000
                """).bind("before", before).fetch().rowsUpdated();
    }

    public Mono<Boolean> isProcessed(String eventId) {
        return databaseClient.sql("SELECT COUNT(*) AS cnt FROM flow_event_dedup WHERE event_id = :eventId")
                .bind("eventId", eventId)
                .map((row, meta) -> row.get("cnt", Long.class))
                .one()
                .map(count -> count != null && count > 0)
                .defaultIfEmpty(false);
    }

    public Mono<Long> markProcessed(String eventId, long instanceId, String eventType) {
        return databaseClient.sql("""
                INSERT IGNORE INTO flow_event_dedup (event_id, instance_id, event_type)
                VALUES (:eventId, :instanceId, :eventType)
                """)
                .bind("eventId", eventId)
                .bind("instanceId", instanceId)
                .bind("eventType", eventType)
                .fetch().rowsUpdated();
    }

    public Mono<Long> cleanupDedup(LocalDateTime before) {
        return databaseClient.sql("DELETE FROM flow_event_dedup WHERE create_time < :before LIMIT 1000")
                .bind("before", before).fetch().rowsUpdated();
    }

    private static String truncate(String error) {
        if (error == null) {
            return "";
        }
        return error.length() <= 500 ? error : error.substring(0, 500);
    }

    public record OutboxRow(long id, String eventId, String eventType, String payload, int retryCount) {
    }
}