package com.rivers.moment.repository;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 动态事件发件箱：与业务写入同事务，Relay 异步投递 MQ
 *
 * @author rivers
 * @since 2026-11-17
 */
@Repository
@Slf4j
public class MomentOutboxRepository {

    private static final String INSERT = """
            INSERT INTO moment_outbox
              (event_id, schema_version, aggregate_type, aggregate_id,
               event_type, event_key, payload, status, retry_count, next_retry_at)
            VALUES (:eventId, 1, 'MOMENT', :momentId,
                    :eventType, :eventKey, :payload, 0, 0, NOW())
            """;

    private static final String CLAIM = """
            SELECT id, payload, retry_count FROM moment_outbox
            WHERE status = 0 AND next_retry_at <= NOW()
            ORDER BY id LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """;

    private final DatabaseClient databaseClient;

    public MomentOutboxRepository(DatabaseClient databaseClient) {
        this.databaseClient = databaseClient;
    }

    public Mono<Void> append(MomentDomainEventRow event) {
        return databaseClient.sql(INSERT)
                .bind("eventId", event.eventId())
                .bind("momentId", event.momentId())
                .bind("eventType", event.eventType())
                .bind("eventKey", event.eventKey())
                .bind("payload", event.payload())
                .fetch().rowsUpdated()
                .onErrorResume(DuplicateKeyException.class, e -> {
                    log.info("[moment-outbox] 事件已存在 key={}", event.eventKey());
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
                        row.get("payload", String.class),
                        row.get("retry_count", Integer.class)))
                .all()
                .collectList()
                .flatMap(rows -> rows.isEmpty() ? Mono.just(rows)
                        : markSending(rows.stream().map(OutboxRow::id).toList())
                          .thenReturn(rows));
    }

    private Mono<Long> markSending(List<Long> ids) {
        String placeholders = java.util.stream.IntStream.range(0, ids.size())
                .mapToObj(index -> ":id" + index)
                .collect(java.util.stream.Collectors.joining(","));
        var spec = databaseClient.sql("""
                UPDATE moment_outbox SET status = 3, last_error = ''
                WHERE status = 0 AND id IN (%s)
                """.formatted(placeholders));
        for (int i = 0; i < ids.size(); i++) {
            spec = spec.bind("id" + i, ids.get(i));
        }
        return spec.fetch().rowsUpdated();
    }

    public Mono<Long> markSent(long id) {
        return databaseClient.sql("""
                UPDATE moment_outbox SET status = 1, sent_at = NOW()
                WHERE id = :id AND status = 3
                """).bind("id", id).fetch().rowsUpdated();
    }

    public Mono<Long> markRetry(long id, int retryCount, String error, LocalDateTime nextRetryAt) {
        int status = retryCount >= 10 ? 2 : 0;
        return databaseClient.sql("""
                UPDATE moment_outbox
                SET status = :status, retry_count = :retryCount,
                    last_error = :error, next_retry_at = :nextRetryAt
                WHERE id = :id AND status = 3
                """)
                .bind("status", status)
                .bind("retryCount", retryCount)
                .bind("error", error == null ? "" : error.substring(0, Math.min(error.length(), 500)))
                .bind("nextRetryAt", nextRetryAt)
                .bind("id", id)
                .fetch().rowsUpdated();
    }

    /** 进程崩溃导致长期停留在“发送中”的事件重新入队（避免审核请求永久不投递） */
    public Mono<Long> reclaimStaleSending(int staleMinutes) {
        return databaseClient.sql("""
                UPDATE moment_outbox
                SET status = 0, next_retry_at = NOW(), retry_count = retry_count + 1,
                    last_error = '发送超时，重新入队'
                WHERE status = 3 AND next_retry_at < (NOW() - INTERVAL :minutes MINUTE)
                """)
                .bind("minutes", staleMinutes)
                .fetch().rowsUpdated();
    }

    public Mono<Long> cleanup(LocalDateTime before) {
        return databaseClient.sql("""
                DELETE FROM moment_outbox
                WHERE status = 1 AND sent_at < :before
                LIMIT 1000
                """).bind("before", before).fetch().rowsUpdated();
    }

    public record MomentDomainEventRow(String eventId, long momentId, String eventType,
                                       String eventKey, String payload) {
    }

    public record OutboxRow(long id, String payload, int retryCount) {
    }
}