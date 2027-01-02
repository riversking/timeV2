package com.rivers.im.mapper;

import com.rivers.im.entity.TimerChatReadCursor;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Mono;

public interface TimerChatReadCursorMapper extends R2dbcPlusRepository<TimerChatReadCursor> {

    default Mono<Long> findCursor(String userId, String chatType, String targetId) {
        return selectFirst(LambdaQuery.of(TimerChatReadCursor.class)
                        .eq(TimerChatReadCursor::getUserId, userId)
                        .eq(TimerChatReadCursor::getChatType, chatType)
                        .eq(TimerChatReadCursor::getTargetId, targetId))
                .map(TimerChatReadCursor::getLastReadMessageId);
    }

    @Modifying
    @Query("""
            INSERT INTO timer_chat_read_cursor
                (user_id, chat_type, target_id, last_read_message_id, create_time, update_time)
            VALUES (:userId, :chatType, :targetId, :messageId, NOW(), NOW())
            ON DUPLICATE KEY UPDATE
                last_read_message_id = GREATEST(last_read_message_id, :messageId),
                update_time = NOW()
            """)
    Mono<Integer> upsertCursor(@Param("userId") String userId,
                               @Param("chatType") String chatType,
                               @Param("targetId") String targetId,
                               @Param("messageId") long messageId);
}
