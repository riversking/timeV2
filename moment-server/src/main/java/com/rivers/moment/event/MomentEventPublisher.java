package com.rivers.moment.event;

import com.rivers.moment.repository.MomentOutboxRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import tools.jackson.databind.ObjectMapper;

/**
 * 动态事件发布：只写 Outbox（与业务同事务），由 Relay 异步投递 RabbitMQ
 *
 * @author rivers
 * @since 2026-11-17
 */
@Component
@Slf4j
public class MomentEventPublisher {

    private final MomentOutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public MomentEventPublisher(MomentOutboxRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    public Mono<Void> append(MomentDomainEvent event) {
        String eventKey = event.eventType() + ":" + event.momentId() + ":" + event.round();
        return Mono.fromCallable(() -> objectMapper.writeValueAsString(event))
                .doOnNext(payload -> log.debug("[moment-event] append type={}, key={}",
                        event.eventType(), eventKey))
                .flatMap(payload -> outboxRepository.append(
                        new MomentOutboxRepository.MomentDomainEventRow(
                                event.eventId(), event.momentId(), event.eventType(),
                                eventKey, payload)));
    }
}