package com.rivers.im.mapper;

import com.rivers.im.entity.TimerMessage;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface TimerMessageMapper extends R2dbcPlusRepository<TimerMessage> {

    /**
     * 私聊历史（双向）：UNION ALL 让两个方向分别命中 (from,to,type,id) 复合索引，
     * 避免 OR 条件下只能走单列索引 + filesort
     */
    @Query("""
            SELECT * FROM (
                SELECT id, from_user_id, to_user_id, group_id, message_type, content, file_url,
                       read_status, sent_time, create_user, create_time, update_user, update_time
                FROM timer_message
                WHERE message_type = 1
                  AND from_user_id = :me
                  AND to_user_id = :peer
                  AND (:beforeId = 0 OR id < :beforeId)
                UNION ALL
                SELECT id, from_user_id, to_user_id, group_id, message_type, content, file_url,
                       read_status, sent_time, create_user, create_time, update_user, update_time
                FROM timer_message
                WHERE message_type = 1
                  AND from_user_id = :peer
                  AND to_user_id = :me
                  AND (:beforeId = 0 OR id < :beforeId)
            ) history
            ORDER BY id DESC
            LIMIT :limit
            """)
    Flux<TimerMessage> selectPrivateHistory(@Param("me") String me,
                                            @Param("peer") String peer,
                                            @Param("beforeId") long beforeId,
                                            @Param("limit") int limit);

    @Query("""
            SELECT id, from_user_id, to_user_id, group_id, message_type, content, file_url,
                   read_status, sent_time, create_user, create_time, update_user, update_time
            FROM timer_message
            WHERE message_type = 1
              AND group_id = :groupId
              AND (:beforeId = 0 OR id < :beforeId)
            ORDER BY id DESC
            LIMIT :limit
            """)
    Flux<TimerMessage> selectGroupHistory(@Param("groupId") long groupId,
                                          @Param("beforeId") long beforeId,
                                          @Param("limit") int limit);

    /**
     * 私聊未读数：对方发给我且 id 大于已读游标的消息
     */
    default Mono<Long> countPrivateUnread(String me, String peer, long afterId) {
        return selectCount(LambdaQuery.of(TimerMessage.class)
                .eq(TimerMessage::getMessageType, 1)
                .eq(TimerMessage::getFromUserId, peer)
                .eq(TimerMessage::getToUserId, me)
                .gt(TimerMessage::getId, afterId));
    }

    /**
     * 私聊会话最新消息 ID（双向），用于将已读游标推进到最新
     */
    @Query("""
            SELECT COALESCE(MAX(id), 0)
            FROM timer_message
            WHERE message_type = 1
              AND ((from_user_id = :me AND to_user_id = :peer)
                OR (from_user_id = :peer AND to_user_id = :me))
            """)
    Mono<Long> maxPrivateMessageId(@Param("me") String me, @Param("peer") String peer);

    /**
     * 群聊未读数：群内其他人发送且 id 大于已读游标的消息
     */
    default Mono<Long> countGroupUnread(long groupId, String me, long afterId) {
        return selectCount(LambdaQuery.of(TimerMessage.class)
                .eq(TimerMessage::getMessageType, 1)
                .eq(TimerMessage::getGroupId, groupId)
                .ne(TimerMessage::getFromUserId, me)
                .gt(TimerMessage::getId, afterId));
    }

    /**
     * 群聊最新消息 ID
     */
    @Query("""
            SELECT COALESCE(MAX(id), 0)
            FROM timer_message
            WHERE message_type = 1
              AND group_id = :groupId
            """)
    Mono<Long> maxGroupMessageId(@Param("groupId") long groupId);
}
