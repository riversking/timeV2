package com.rivers.nba.repository;

import com.rivers.nba.entity.PlayerSeasonHistory;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 球员历年数据 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-11-01
 */
public interface PlayerSeasonHistoryRepository extends R2dbcPlusRepository<PlayerSeasonHistory>,
        PlayerSeasonHistoryUpsertRepository {

    default Flux<PlayerSeasonHistory> findByPlayerId(long playerId) {
        return selectList(LambdaQuery.of(PlayerSeasonHistory.class)
                .eq(PlayerSeasonHistory::getPlayerId, playerId)
                .orderByDesc(PlayerSeasonHistory::getSeason)
                .orderByAsc(PlayerSeasonHistory::getSeasonType)
                .orderByAsc(PlayerSeasonHistory::getId));
    }

    default Mono<Long> countBySeasonType(int season, int seasonType) {
        return selectCount(LambdaQuery.of(PlayerSeasonHistory.class)
                .eq(PlayerSeasonHistory::getSeason, season)
                .eq(PlayerSeasonHistory::getSeasonType, seasonType));
    }

    @Modifying
    @Query("DELETE FROM player_season_history WHERE season = :season AND season_type = :seasonType")
    Mono<Long> deleteBySeasonType(int season, int seasonType);
}
