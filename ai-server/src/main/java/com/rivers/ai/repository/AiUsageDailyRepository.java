package com.rivers.ai.repository;

import com.rivers.ai.entity.AiUsageDailyEntity;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

/**
 * 使用实体占位类型，仅执行聚合写入。
 */
@Repository
public interface AiUsageDailyRepository extends ReactiveCrudRepository<AiUsageDailyEntity, String> {

    @Modifying
    @Query("""
            INSERT INTO ai_usage_daily(user_id, stat_date, requests, tokens_in, tokens_out)
            VALUES (:userId, :statDate, 1, :tokensIn, :tokensOut)
            ON DUPLICATE KEY UPDATE requests = requests + 1,
                tokens_in = tokens_in + :tokensIn, tokens_out = tokens_out + :tokensOut
            """)
    Mono<Long> upsert(@Param("userId") String userId,
                      @Param("statDate") LocalDate statDate,
                      @Param("tokensIn") int tokensIn,
                      @Param("tokensOut") int tokensOut);
}