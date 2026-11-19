package com.rivers.nba.repository;

import com.rivers.nba.entity.GameDetailEntity;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 比赛详情缓存 Repository（R2DBC）
 *
 * @author rivers
 * @since 2026-11-06
 */
public interface GameDetailRepository extends ReactiveCrudRepository<GameDetailEntity, Long> {

    Mono<GameDetailEntity> findByGameId(Integer gameId);

    Flux<GameDetailEntity> findByGameIdIn(java.util.Collection<Integer> gameIds);

    @Modifying
    @Query("""
            INSERT INTO game_detail (game_id, detail_json, is_final, create_time, update_time)
            VALUES (:gameId, :detailJson, :isFinal, NOW(), NOW())
            ON DUPLICATE KEY UPDATE detail_json = VALUES(detail_json), is_final = VALUES(is_final),
            update_time = NOW()
            """)
    Mono<Long> upsert(int gameId, String detailJson, boolean isFinal);
}
