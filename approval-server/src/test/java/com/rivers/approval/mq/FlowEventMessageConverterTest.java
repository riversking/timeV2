package com.rivers.approval.mq;

import com.rivers.approval.event.FlowEvent;
import com.rivers.approval.event.FlowEventMetadata;
import com.rivers.approval.event.InstanceCompletedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlowEventMessageConverterTest {

    private final FlowEventMessageConverter converter =
            new FlowEventMessageConverter(JsonMapper.builder().build());

    @Test
    void businessKeySurvivesRoundTrip() {
        var meta = FlowEventMetadata.of(9L, "INST-9", "INSTANCE_COMPLETED")
                .withBusinessKey("moment:23:2");
        FlowEvent event = InstanceCompletedEvent.of(meta, "NORMAL");

        Message message = converter.toMessage(event, new MessageProperties());
        FlowEvent restored = (FlowEvent) converter.fromMessage(message);

        assertEquals("moment:23:2", restored.metadata().businessKey());
        assertEquals("INST-9", restored.metadata().instanceNo());
    }
}