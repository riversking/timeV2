package com.rivers.ai.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

/**
 * AI 每日用量聚合写入（联合主键，仅执行 upsert）。
 */
@Repository
@RequiredArgsConstructor
public class AiUsageDailyRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO ai_usage_daily(user_id, stat_date, requests, tokens_in, tokens_out)
            VALUES (:userId, :statDate, 1, :tokensIn, :tokensOut)
            ON DUPLICATE KEY UPDATE requests = requests + 1,
                tokens_in = tokens_in + :tokensIn, tokens_out = tokens_out + :tokensOut
            """;

    private final DatabaseClient databaseClient;

    public Mono<Long> upsert(String userId, LocalDate statDate, int tokensIn, int tokensOut) {
        return databaseClient.sql(UPSERT_SQL)
                .bind("userId", userId)
                .bind("statDate", statDate)
                .bind("tokensIn", tokensIn)
                .bind("tokensOut", tokensOut)
                .fetch()
                .rowsUpdated();
    }
}
