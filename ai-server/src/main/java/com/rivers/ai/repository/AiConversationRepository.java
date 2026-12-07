package com.rivers.ai.repository;

import com.rivers.ai.entity.AiConversation;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AiConversationRepository extends ReactiveCrudRepository<AiConversation, Long> {

    @Query("SELECT * FROM ai_conversation WHERE id = :id AND user_id = :userId AND is_deleted = 0")
    Mono<AiConversation> findOwned(@Param("id") long id, @Param("userId") String userId);

    @Query("SELECT COUNT(*) FROM ai_conversation WHERE user_id = :userId AND is_deleted = 0")
    Mono<Long> countOwned(@Param("userId") String userId);

    @Query("""
            SELECT * FROM ai_conversation WHERE user_id = :userId AND is_deleted = 0
            ORDER BY update_time DESC, id DESC LIMIT :limit OFFSET :offset
            """)
    Flux<AiConversation> pageOwned(@Param("userId") String userId,
                                   @Param("limit") int limit,
                                   @Param("offset") long offset);

    @Modifying
    @Query("UPDATE ai_conversation SET update_time = NOW() WHERE id = :id AND is_deleted = 0")
    Mono<Long> touch(@Param("id") long id);

    @Modifying
    @Query("UPDATE ai_conversation SET is_deleted = 1, update_time = NOW()"
            + " WHERE id = :id AND user_id = :userId AND is_deleted = 0")
    Mono<Long> softDelete(@Param("id") long id, @Param("userId") String userId);
}