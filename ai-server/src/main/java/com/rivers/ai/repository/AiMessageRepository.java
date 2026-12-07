package com.rivers.ai.repository;

import com.rivers.ai.entity.AiMessage;
import org.springframework.data.repository.query.Param;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AiMessageRepository extends ReactiveCrudRepository<AiMessage, Long> {

    @Query("""
            SELECT * FROM ai_message WHERE conversation_id = :conversationId AND is_deleted = 0
            ORDER BY id ASC LIMIT :limit OFFSET :offset
            """)
    Flux<AiMessage> page(@Param("conversationId") long conversationId,
                         @Param("limit") int limit,
                         @Param("offset") long offset);

    @Query("SELECT COUNT(*) FROM ai_message WHERE conversation_id = :conversationId AND is_deleted = 0")
    Mono<Long> count(@Param("conversationId") long conversationId);

    @Query("""
            SELECT * FROM ai_message WHERE conversation_id = :conversationId
            AND is_deleted = 0 AND status = 1 AND role IN ('user', 'assistant')
            ORDER BY id DESC LIMIT :limit
            """)
    Flux<AiMessage> findRecent(@Param("conversationId") long conversationId, @Param("limit") int limit);
}