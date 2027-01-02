package com.rivers.approval.mq;

import com.rivers.approval.engine.FlowExecutor;
import com.rivers.approval.event.*;
import com.rivers.approval.repository.FlowEventOutboxRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * 引擎队列消费者：将 RabbitMQ 消息桥接进 FlowExecutor 的推进方法。
 *
 * <p>单消费者（concurrency=1）严格 FIFO；listener 侧配置 3 次重试，
 * 重试耗尽后拒绝并不重新入队（进入 DLQ），毒消息不会无限循环。
 *
 * <p>幂等：消息头携带 Outbox 事件ID，成功处理后才写入去重表；
 * 重复投递直接跳过，失败重试仍可继续处理。
 */
@Component
@Slf4j
public class FlowEventConsumer {

    private final FlowExecutor executor;

    private final FlowEventOutboxRepository outboxRepository;

    public FlowEventConsumer(FlowExecutor executor, FlowEventOutboxRepository outboxRepository) {
        this.executor = executor;
        this.outboxRepository = outboxRepository;
    }

    @RabbitListener(queues = FlowRabbitConfig.ENGINE_QUEUE, concurrency = "1",
            containerFactory = FlowRabbitConfig.LISTENER_FACTORY)
    public void onEngineEvent(Message message, FlowEvent event) {
        String eventId = message.getMessageProperties()
                .getHeader(FlowEventMessageConverter.EVENT_ID_HEADER);
        handleEngineEvent(eventId, event).block(Duration.ofSeconds(30));
    }

    private Mono<Void> handleEngineEvent(String eventId, FlowEvent event) {
        Mono<Boolean> processed = eventId == null || eventId.isBlank()
                ? Mono.just(false) : outboxRepository.isProcessed(eventId);
        return processed.flatMap(done -> {
            if (Boolean.TRUE.equals(done)) {
                log.info("[FlowEventConsumer] 重复事件跳过 eventId={}, type={}, instanceId={}",
                        eventId, event.eventType(), event.instanceId());
                return Mono.empty();
            }
            Mono<Void> execution = switch (event) {
                case InstanceStartedEvent e -> executor.onInstanceStarted(e);
                case NodeCompletedEvent e -> executor.onNodeCompleted(e);
                case TaskCompletedEvent e -> executor.onTaskCompleted(e);
                case InstanceCompletedEvent _, NodeStartedEvent _, TaskCreatedEvent _ -> Mono.empty();
            };
            // 处理成功后才标记：失败重试时同一事件仍会被再次处理
            return execution.then(eventId == null || eventId.isBlank()
                    ? Mono.empty()
                    : outboxRepository.markProcessed(eventId, event.instanceId(), event.eventType()).then());
        });
    }

    /**
     * 死信监听：仅记录告警，便于人工介入排查毒消息。
     */
    @RabbitListener(queues = {FlowRabbitConfig.ENGINE_DLQ, FlowRabbitConfig.AUDIT_DLQ})
    public void onDeadLetter(Message message) {
        log.error("[FlowEventConsumer] 死信消息 queue={}, headers={}, body={}",
                message.getMessageProperties().getConsumerQueue(),
                message.getMessageProperties().getHeaders(),
                new String(message.getBody()));
    }
}