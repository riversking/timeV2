package com.rivers.approval.mq;

import com.rivers.approval.engine.FlowExecutor;
import com.rivers.approval.event.FlowEventMetadata;
import com.rivers.approval.event.NodeIdentity;
import com.rivers.approval.event.NodeCompletedEvent;
import com.rivers.approval.repository.FlowEventOutboxRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import reactor.core.publisher.Mono;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FlowEventConsumerTest {

    @Mock
    private FlowExecutor executor;

    @Mock
    private FlowEventOutboxRepository outboxRepository;

    @Test
    void duplicateEventIsSkipped() {
        when(outboxRepository.isProcessed("e1")).thenReturn(Mono.just(true));
        var consumer = new FlowEventConsumer(executor, outboxRepository);

        consumer.onEngineEvent(message("e1"), nodeCompletedEvent());

        verify(executor, never()).onNodeCompleted(any());
    }

    @Test
    void newEventIsProcessedThenMarked() {
        when(outboxRepository.isProcessed("e2")).thenReturn(Mono.just(false));
        when(executor.onNodeCompleted(any())).thenReturn(Mono.empty());
        when(outboxRepository.markProcessed("e2", 9L, "NODE_COMPLETED")).thenReturn(Mono.just(1L));
        var consumer = new FlowEventConsumer(executor, outboxRepository);

        consumer.onEngineEvent(message("e2"), nodeCompletedEvent());

        verify(executor).onNodeCompleted(any());
        verify(outboxRepository).markProcessed("e2", 9L, "NODE_COMPLETED");
    }

    private static Message message(String eventId) {
        var props = new MessageProperties();
        props.setHeader(FlowEventMessageConverter.EVENT_ID_HEADER, eventId);
        return new Message(new byte[0], props);
    }

    private static NodeCompletedEvent nodeCompletedEvent() {
        var meta = FlowEventMetadata.of(9L, "INST-9", "NODE_COMPLETED");
        return NodeCompletedEvent.of(meta, new NodeIdentity(1L, "n1", "节点", "USER_TASK"), Map.of(), null);
    }
}