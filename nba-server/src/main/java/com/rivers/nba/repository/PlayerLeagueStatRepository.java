package com.rivers.nba.repository;

import com.rivers.nba.entity.PlayerLeagueStat;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 球员赛季联盟对比 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-11-01
 */
public interface PlayerLeagueStatRepository extends R2dbcPlusRepository<PlayerLeagueStat>,
        PlayerLeagueStatUpsertRepository {

    /**
     * 球员全部赛季的联盟对比行（按赛季倒序、指标顺序）
     */
    default Flux<PlayerLeagueStat> findByPlayerId(long playerId) {
        return selectList(LambdaQuery.of(PlayerLeagueStat.class)
                .eq(PlayerLeagueStat::getPlayerId, playerId)
                .orderByDesc(PlayerLeagueStat::getSeason)
                .orderByAsc(PlayerLeagueStat::getSortNo)
                .orderByAsc(PlayerLeagueStat::getId));
    }

    /**
     * 指定赛季已落库的对比行数（判断历史赛季是否需要回填）
     */
    default Mono<Long> countBySeason(int season) {
        return selectCount(LambdaQuery.of(PlayerLeagueStat.class)
                .eq(PlayerLeagueStat::getSeason, season));
    }

    /**
     * 清理指定赛季（同步后整季重算）
     */
    @Modifying
    @Query("DELETE FROM player_season_league_stat WHERE season = :season")
    Mono<Long> deleteBySeason(int season);
}
