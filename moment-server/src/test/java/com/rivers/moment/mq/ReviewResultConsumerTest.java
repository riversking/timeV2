package com.rivers.moment.mq;

import com.rivers.moment.client.ApprovalClient;
import com.rivers.moment.entity.Moment;
import com.rivers.moment.repository.MomentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewResultConsumerTest {

    @Mock
    private MomentRepository momentRepository;

    @Mock
    private ApprovalClient approvalClient;

    @Test
    void resolvesMomentByBusinessKeyWhenInstanceNotBound() {
        Moment moment = new Moment();
        moment.setId(23L);
        moment.setStatus("PENDING_REVIEW");
        moment.setReviewRound(2);

        when(momentRepository.findByReviewInstanceId("9")).thenReturn(Mono.empty());
        when(momentRepository.findById(23L)).thenReturn(Mono.just(moment));
        when(approvalClient.getResult("INST-9"))
                .thenReturn(Mono.just(new ApprovalClient.ReviewResult("APPROVED", "ok")));
        when(momentRepository.approveIfPending(eq(23L), eq(2), any(LocalDateTime.class)))
                .thenReturn(Mono.just(1L));

        new ReviewResultConsumer(momentRepository, approvalClient, JsonMapper.builder().build())
                .onApprovalEvent(message());

        verify(momentRepository).approveIfPending(eq(23L), eq(2), any(LocalDateTime.class));
    }

    @Test
    void unboundMomentIsRetriedViaException() {
        when(momentRepository.findByReviewInstanceId("9")).thenReturn(Mono.empty());
        when(momentRepository.findById(23L)).thenReturn(Mono.empty());

        var consumer = new ReviewResultConsumer(momentRepository, approvalClient,
                JsonMapper.builder().build());

        assertThrows(IllegalStateException.class, () -> consumer.onApprovalEvent(message()));
    }

    private static Message message() {
        String json = """
                {"metadata":{"eventType":"INSTANCE_COMPLETED","instanceId":9,
                "instanceNo":"INST-9","businessKey":"moment:23:2"}}
                """;
        return new Message(json.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }
}