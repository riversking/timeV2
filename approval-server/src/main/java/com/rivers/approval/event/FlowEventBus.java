package com.rivers.approval.event;

import com.rivers.approval.repository.FlowEventOutboxRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.scheduler.Schedulers;

import java.util.UUID;

/**
 * 流程事件总线（Outbox 生产端门面）。
 *
 * <p>所有 Handler/Service 仍调用 {@link #publish(FlowEvent)}，事件先写入
 * {@code flow_event_outbox}，由 {@code FlowEventOutboxRelay} 异步投递到 fanout 交换机
 * {@code approval.flow.exchange}（引擎队列 + 审计队列）。broker 抖动或重启时事件
 * 保留在库内重试，不再随进程内调用失败而丢失。
 *
 * <p>注意：写入为异步（boundedElastic），保证不阻塞事件循环；极端情况下
 * “业务已提交、Outbox 尚未写入时进程崩溃”仍有窗口，需由业务幂等兜底。
 */
@Component
@Slf4j
public class FlowEventBus {

    private final FlowEventOutboxRepository outboxRepository;

    private final tools.jackson.databind.ObjectMapper objectMapper;

    public FlowEventBus(FlowEventOutboxRepository outboxRepository,
                        tools.jackson.databind.ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * 发布事件（写入发件箱）。fanout 交换机忽略 routing key。
     */
    public void publish(FlowEvent event) {
        if (event == null) {
            log.warn("[FlowEventBus] 忽略 null 事件");
            return;
        }
        try {
            String eventId = UUID.randomUUID().toString().replace("-", "");
            String payload = objectMapper.writeValueAsString(event);
            outboxRepository.append(eventId, event.eventType(), event.instanceId(), payload)
                    .subscribeOn(Schedulers.boundedElastic())
                    .subscribe(
                            ignored -> log.debug("[FlowEventBus] 事件已入箱 type={}, eventId={}, instanceId={}",
                                    event.eventType(), eventId, event.instanceId()),
                            e -> log.error("[FlowEventBus] 事件入箱失败 type={}, instanceId={}",
                                    event.eventType(), event.instanceId(), e));
        } catch (Exception e) {
            log.error("[FlowEventBus] 事件序列化失败 type={}, instanceId={}",
                    event.eventType(), event.instanceId(), e);
        }
    }
}