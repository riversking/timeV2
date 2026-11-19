package com.rivers.approval.mq;

import com.rivers.approval.repository.FlowEventOutboxRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 审批事件 Outbox 投递：短事务认领（SKIP LOCKED）→ 事务外发送 MQ → 标记结果。
 * 发送失败按指数退避重试，10 次后放弃并告警；长时间“发送中”的行会重新入队。
 */
@Component
@Slf4j
public class FlowEventOutboxRelay {

    private final FlowEventOutboxRepository outboxRepository;
    private final TransactionalOperator txOperator;
    private final RabbitTemplate rabbitTemplate;

    @Value("${approval.outbox.batch-size:50}")
    private int batchSize;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public FlowEventOutboxRelay(FlowEventOutboxRepository outboxRepository,
                                TransactionalOperator txOperator,
                                RabbitTemplate rabbitTemplate) {
        this.outboxRepository = outboxRepository;
        this.txOperator = txOperator;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelayString = "${approval.outbox.poll-interval-ms:500}")
    public void relay() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        relayCycle()
                .doFinally(signal -> running.set(false))
                .subscribe(null, e -> log.error("[approval-outbox] relay 异常", e));
    }

    private Mono<Void> relayCycle() {
        return txOperator.transactional(outboxRepository.claim(batchSize))
                .flatMapMany(Flux::fromIterable)
                .concatMap(this::publishAndMark)
                .then();
    }

    private Mono<Void> publishAndMark(FlowEventOutboxRepository.OutboxRow row) {
        return Mono.fromRunnable(() -> rabbitTemplate.send(
                        FlowRabbitConfig.FLOW_EXCHANGE, "", toMessage(row)))
                .subscribeOn(Schedulers.boundedElastic())
                .then(Mono.just(true))
                .onErrorResume(e -> {
                    log.warn("[approval-outbox] 发送失败 id={}, eventId={}, retry={}",
                            row.id(), row.eventId(), row.retryCount(), e);
                    return Mono.just(false);
                })
                .flatMap(sent -> sent
                        ? outboxRepository.markSent(row.id())
                        : outboxRepository.markRetry(row.id(), row.retryCount() + 1,
                                "publish failed", nextRetryAt(row.retryCount() + 1)))
                .then();
    }

    private static Message toMessage(FlowEventOutboxRepository.OutboxRow row) {
        var props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding(StandardCharsets.UTF_8.name());
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        props.setHeader(FlowEventMessageConverter.TYPE_HEADER, row.eventType());
        props.setHeader(FlowEventMessageConverter.EVENT_ID_HEADER, row.eventId());
        return new Message(row.payload().getBytes(StandardCharsets.UTF_8), props);
    }

    private LocalDateTime nextRetryAt(int retryCount) {
        long delaySeconds = Math.min(300, 5L << Math.min(retryCount, 6));
        return LocalDateTime.now().plusSeconds(delaySeconds);
    }

    /** 崩溃恢复：发送中超时行重新入队 */
    @Scheduled(fixedDelay = 60_000L)
    public void reclaimStaleSending() {
        outboxRepository.reclaimStaleSending(10)
                .subscribe(count -> {
                    if (count > 0) {
                        log.warn("[approval-outbox] 回收发送中超时事件 {} 条", count);
                    }
                }, e -> log.warn("[approval-outbox] 回收失败", e));
    }

    /** 已发送事件与去重记录保留 7 天 */
    @Scheduled(cron = "0 40 3 * * *")
    public void cleanup() {
        LocalDateTime before = LocalDateTime.now().minusDays(7);
        outboxRepository.cleanup(before)
                .subscribe(count -> log.info("[approval-outbox] 清理已发送事件 {} 条", count),
                        e -> log.warn("[approval-outbox] 清理失败", e));
        outboxRepository.cleanupDedup(before)
                .subscribe(count -> log.info("[approval-outbox] 清理去重记录 {} 条", count),
                        e -> log.warn("[approval-outbox] 清理去重记录失败", e));
    }
}