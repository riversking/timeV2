package com.rivers.im.service.impl;

import com.rivers.im.mapper.TimerChatReadCursorMapper;
import com.rivers.im.mapper.TimerGroupMemberMapper;
import com.rivers.im.mapper.TimerMessageMapper;
import com.rivers.im.service.IChatReadService.ConversationKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatReadServiceImplTest {

    private TimerMessageMapper messageMapper;

    private TimerChatReadCursorMapper readCursorMapper;

    private ReactiveValueOperations<String, String> valueOps;

    private ChatReadServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        messageMapper = mock(TimerMessageMapper.class);
        readCursorMapper = mock(TimerChatReadCursorMapper.class);
        ReactiveStringRedisTemplate redisTemplate = mock(ReactiveStringRedisTemplate.class);
        valueOps = mock(ReactiveValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        service = new ChatReadServiceImpl(messageMapper, mock(TimerGroupMemberMapper.class),
                readCursorMapper, redisTemplate);
    }

    @Test
    void returnsPrivateUnreadCountUsingReadCursor() {
        when(readCursorMapper.findCursor("u1", "private", "u2")).thenReturn(Mono.just(10L));
        when(messageMapper.countPrivateUnread("u1", "u2", 10L)).thenReturn(Mono.just(3L));

        StepVerifier.create(service.unreadCounts("u1", List.of(new ConversationKey("private", "u2"))))
                .assertNext(res -> {
                    assertEquals(200, res.getCode());
                    assertNotNull(res.getData());
                    assertEquals(3L, res.getData().get("u2"));
                })
                .verifyComplete();
    }

    @Test
    void markReadAdvancesCursorToLatestMessageId() {
        when(messageMapper.maxPrivateMessageId("u1", "u2")).thenReturn(Mono.just(99L));
        when(readCursorMapper.upsertCursor("u1", "private", "u2", 99L)).thenReturn(Mono.just(1));
        when(valueOps.set(eq("im:chat:read:u1:private:u2"), eq("99"), eq(Duration.ofDays(90))))
                .thenReturn(Mono.just(true));

        StepVerifier.create(service.markRead("u1", "private", "u2"))
                .assertNext(res -> assertEquals(200, res.getCode()))
                .verifyComplete();
        verify(readCursorMapper).upsertCursor("u1", "private", "u2", 99L);
        verify(valueOps).set("im:chat:read:u1:private:u2", "99", Duration.ofDays(90));
    }

    @Test
    void migratesLegacyRedisCursorWhenDbCursorMissing() {
        when(readCursorMapper.findCursor("u1", "private", "u2")).thenReturn(Mono.empty());
        when(valueOps.get("im:chat:read:u1:private:u2")).thenReturn(Mono.just("10"));
        when(readCursorMapper.upsertCursor("u1", "private", "u2", 10L)).thenReturn(Mono.just(1));
        when(messageMapper.countPrivateUnread("u1", "u2", 10L)).thenReturn(Mono.just(3L));

        StepVerifier.create(service.unreadCounts("u1", List.of(new ConversationKey("private", "u2"))))
                .assertNext(res -> assertEquals(3L, res.getData().get("u2")))
                .verifyComplete();
        verify(readCursorMapper).upsertCursor("u1", "private", "u2", 10L);
    }

    @Test
    void invalidConversationDoesNotQueryMessages() {
        StepVerifier.create(service.markRead("u1", "unknown", "u2"))
                .assertNext(res -> assertEquals(500, res.getCode()))
                .verifyComplete();
        verify(messageMapper, org.mockito.Mockito.never()).maxPrivateMessageId(anyString(), anyString());
    }
}
