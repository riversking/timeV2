package com.rivers.approval.service.impl;

import com.rivers.approval.record.BatchTaskReq;
import com.rivers.approval.repository.ReviewTaskRepository;

import com.rivers.approval.service.ITaskService;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReviewCenterServiceTimeoutTest {

    @Test
    void slowActionFailsWithTimeoutCode() {
        ReviewTaskRepository repository = mock(ReviewTaskRepository.class);
        ITaskService taskService = mock(ITaskService.class);
        when(repository.filterAllowed(anyList(), any())).thenReturn(Flux.just("T-1"));
        when(taskService.approve(any())).thenReturn(Mono.never());

        ReviewCenterService service = new ReviewCenterService(
                repository, taskService, new ObjectMapper(), 100);

        StepVerifier.create(service.batchApprove(
                        new BatchTaskReq(List.of("T-1"), ""), "u1", "n1", "moment_review"))
                .assertNext(res -> {
                    assertEquals(List.of(), res.success());
                    assertEquals(1, res.failures().size());
                    assertEquals("TIMEOUT", res.failures().get(0).code());
                })
                .verifyComplete();
    }

    @Test
    void fastActionSucceeds() {
        ReviewTaskRepository repository = mock(ReviewTaskRepository.class);
        ITaskService taskService = mock(ITaskService.class);
        when(repository.filterAllowed(anyList(), any())).thenReturn(Flux.just("T-2"));
        when(taskService.approve(any())).thenReturn(Mono.just(com.rivers.core.vo.ResultVO.ok(
                com.rivers.proto.FlowTaskRes.newBuilder().build())));

        ReviewCenterService service = new ReviewCenterService(
                repository, taskService, new ObjectMapper(), 2000);

        StepVerifier.create(service.batchApprove(
                        new BatchTaskReq(List.of("T-2"), ""), "u1", "n1", "moment_review"))
                .assertNext(res -> assertEquals(List.of("T-2"), res.success()))
                .verifyComplete();
    }
}