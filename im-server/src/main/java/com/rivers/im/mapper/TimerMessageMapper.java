package com.rivers.im.mapper;

import com.rivers.im.entity.TimerMessage;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

public interface TimerMessageMapper extends ReactiveCrudRepository<TimerMessage, Long> {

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
}