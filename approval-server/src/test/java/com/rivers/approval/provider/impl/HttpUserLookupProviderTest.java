package com.rivers.approval.provider.impl;

import com.rivers.approval.client.UserServiceClient;
import com.rivers.core.vo.ResultVO;
import com.rivers.proto.UserDetailRes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HttpUserLookupProviderTest {

    private UserServiceClient client;

    private HttpUserLookupProvider provider;

    @BeforeEach
    void setUp() {
        client = mock(UserServiceClient.class);
        provider = new HttpUserLookupProvider(client, 2000);
    }

    @Test
    void existingUserReturnsTrue() {
        when(client.getUserDetail(any())).thenReturn(
                Mono.just(ResultVO.ok(UserDetailRes.newBuilder().build())));

        StepVerifier.create(provider.exists("u1"))
                .expectNext(true)
                .verifyComplete();
    }

    @Test
    void explicitNotFoundDegradesToFalse() {
        when(client.getUserDetail(any())).thenReturn(
                Mono.just(ResultVO.<UserDetailRes>fail("用户不存在")));

        StepVerifier.create(provider.exists("literal-name"))
                .expectNext(false)
                .verifyComplete();
    }

    @Test
    void remoteFailureFailsInsteadOfDegrading() {
        AtomicInteger calls = new AtomicInteger();
        when(client.getUserDetail(any())).thenAnswer(invocation -> Mono.defer(() -> {
            calls.incrementAndGet();
            return Mono.error(new IllegalStateException("connect refused"));
        }));

        StepVerifier.create(provider.exists("u2"))
                .expectError(IllegalStateException.class)
                .verify(Duration.ofSeconds(5));
        org.junit.jupiter.api.Assertions.assertEquals(2, calls.get());
    }

    @Test
    void timeoutAfterRetryFails() {
        when(client.getUserDetail(any())).thenReturn(Mono.never());
        HttpUserLookupProvider fast = new HttpUserLookupProvider(client, 50);

        StepVerifier.create(fast.exists("u3"))
                .expectError(IllegalStateException.class)
                .verify(Duration.ofSeconds(5));
    }

    @Test
    void successWithoutDataIsProtocolError() {
        when(client.getUserDetail(any())).thenReturn(
                Mono.just(ResultVO.<UserDetailRes>ok(200, "ok", null)));

        StepVerifier.create(provider.exists("u4"))
                .expectError(IllegalStateException.class)
                .verify(Duration.ofSeconds(5));
    }

    @Test
    void blankUserSkipsRemoteCall() {
        AtomicInteger calls = new AtomicInteger();
        when(client.getUserDetail(any())).thenAnswer(invocation -> {
            calls.incrementAndGet();
            return Mono.empty();
        });

        StepVerifier.create(provider.exists(" "))
                .expectNext(false)
                .verifyComplete();
        org.junit.jupiter.api.Assertions.assertEquals(0, calls.get());
    }
}