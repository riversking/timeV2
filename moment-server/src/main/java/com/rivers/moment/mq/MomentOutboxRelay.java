package com.rivers.moment.mq;

import com.rivers.moment.config.MomentRabbitConfig;
import com.rivers.moment.repository.MomentOutboxRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Outbox 投递：短事务认领（SKIP LOCKED）→ 事务外发送 MQ → 标记结果。
 *
 * @author rivers
 * @since 2026-11-17
 */
@Component
@Slf4j
public class MomentOutboxRelay {

    private final MomentOutboxRepository outboxRepository;
    private final TransactionalOperator txOperator;
    private final RabbitTemplate rabbitTemplate;

    @Value("${moment.outbox.batch-size:50}")
    private int batchSize;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public MomentOutboxRelay(MomentOutboxRepository outboxRepository,
                             TransactionalOperator txOperator,
                             RabbitTemplate rabbitTemplate) {
        this.outboxRepository = outboxRepository;
        this.txOperator = txOperator;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelayString = "${moment.outbox.poll-interval-ms:500}")
    public void relay() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        relayCycle()
                .doFinally(signal -> running.set(false))
                .subscribe(null, e -> log.error("[moment-outbox] relay 异常", e));
    }

    private Mono<Void> relayCycle() {
        return txOperator.transactional(outboxRepository.claim(batchSize))
                .flatMapMany(Flux::fromIterable)
                .concatMap(this::publishAndMark)
                .then();
    }

    private Mono<Void> publishAndMark(MomentOutboxRepository.OutboxRow row) {
        return Mono.fromRunnable(() -> rabbitTemplate.convertAndSend(
                        MomentRabbitConfig.REVIEW_EXCHANGE,
                        MomentRabbitConfig.REVIEW_REQUEST_KEY,
                        row.payload()))
                .subscribeOn(Schedulers.boundedElastic())
                .then(Mono.just(true))
                .onErrorResume(e -> {
                    log.warn("[moment-outbox] 发送失败 id={}, retry={}", row.id(), row.retryCount(), e);
                    return Mono.just(false);
                })
                .flatMap(sent -> sent
                        ? outboxRepository.markSent(row.id())
                        : outboxRepository.markRetry(row.id(), row.retryCount() + 1,
                                "publish failed", nextRetryAt(row.retryCount() + 1)))
                .then();
    }

    private LocalDateTime nextRetryAt(int retryCount) {
        long delaySeconds = Math.min(300, 5L << Math.min(retryCount, 6));
        return LocalDateTime.now().plusSeconds(delaySeconds);
    }

    /** 发送中超时行重新入队：进程在标记发送中后崩溃时，审核请求不能永久卡住 */
    @Scheduled(fixedDelay = 60_000L)
    public void reclaimStaleSending() {
        outboxRepository.reclaimStaleSending(10)
                .subscribe(count -> {
                    if (count > 0) {
                        log.warn("[moment-outbox] 回收发送中超时事件 {} 条", count);
                    }
                }, e -> log.warn("[moment-outbox] 回收失败", e));
    }

    /** 已发送事件保留 7 天，定时清理避免表膨胀 */
    @Scheduled(cron = "0 30 3 * * *")
    public void cleanup() {
        outboxRepository.cleanup(LocalDateTime.now().minusDays(7))
                .subscribe(count -> log.info("[moment-outbox] 清理已发送事件 {} 条", count),
                        e -> log.warn("[moment-outbox] 清理失败", e));
    }
}