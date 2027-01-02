package com.rivers.nba.repository;

import com.rivers.nba.entity.GameDetailEntity;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 比赛详情缓存 Repository（R2DBC）
 *
 * @author rivers
 * @since 2026-11-06
 */
public interface GameDetailRepository extends R2dbcPlusRepository<GameDetailEntity> {

    default Mono<GameDetailEntity> findByGameId(Integer gameId) {
        return selectFirst(LambdaQuery.of(GameDetailEntity.class)
                .eq(GameDetailEntity::getGameId, gameId));
    }

    default Flux<GameDetailEntity> findByGameIdIn(java.util.Collection<Integer> gameIds) {
        if (gameIds == null || gameIds.isEmpty()) {
            return Flux.empty();
        }
        return selectList(LambdaQuery.of(GameDetailEntity.class)
                .in(GameDetailEntity::getGameId, gameIds));
    }

    @Modifying
    @Query("""
            INSERT INTO game_detail (game_id, detail_json, is_final, create_time, update_time)
            VALUES (:gameId, :detailJson, :isFinal, NOW(), NOW())
            ON DUPLICATE KEY UPDATE detail_json = VALUES(detail_json), is_final = VALUES(is_final),
            update_time = NOW()
            """)
    Mono<Long> upsert(int gameId, String detailJson, boolean isFinal);
}
