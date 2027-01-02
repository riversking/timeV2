package com.rivers.ai.repository;

import com.rivers.ai.entity.AiConversation;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Mono;

public interface AiConversationRepository extends R2dbcPlusRepository<AiConversation> {

    @Modifying
    @Query("UPDATE ai_conversation SET update_time = NOW() WHERE id = :id AND is_deleted = 0")
    Mono<Long> touch(@Param("id") long id);

    @Modifying
    @Query("UPDATE ai_conversation SET is_deleted = 1, update_time = NOW()"
            + " WHERE id = :id AND user_id = :userId AND is_deleted = 0")
    Mono<Long> softDelete(@Param("id") long id, @Param("userId") String userId);
}