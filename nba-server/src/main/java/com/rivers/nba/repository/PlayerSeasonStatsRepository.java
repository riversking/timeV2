package com.rivers.nba.repository;

import com.rivers.nba.entity.PlayerSeasonStat;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 球员赛季统计 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-16
 */
public interface PlayerSeasonStatsRepository extends R2dbcPlusRepository<PlayerSeasonStat> {

    default Flux<PlayerSeasonStat> findBySeason(int season) {
        return selectList(LambdaQuery.of(PlayerSeasonStat.class)
                .eq(PlayerSeasonStat::getSeason, season)
                .orderByAsc(PlayerSeasonStat::getId));
    }

    /**
     * 库内有数据的全部赛季（联盟对比按赛季预计算）
     */
    @Query("SELECT DISTINCT season FROM player_season_stats WHERE is_deleted = 0 ORDER BY season DESC")
    Flux<Integer> findSeasons();

    /**
     * 指定赛季有出场数据的球员数（联盟对比回填完整性校验）
     */
    default Mono<Long> countPlayedBySeason(int season) {
        return selectCount(LambdaQuery.of(PlayerSeasonStat.class)
                .eq(PlayerSeasonStat::getSeason, season)
                .gt(PlayerSeasonStat::getGames, 0));
    }

    /**
     * 库内最新（有数据）赛季，空表返回 0
     */
    @Query("SELECT COALESCE(MAX(season), 0) FROM player_season_stats WHERE is_deleted = 0")
    Mono<Integer> latestSeason();

    /**
     * 指定赛季的行数（同步前判断历史赛季是否已回填）
     */
    default Mono<Long> countBySeason(int season) {
        return selectCount(LambdaQuery.of(PlayerSeasonStat.class)
                .eq(PlayerSeasonStat::getSeason, season));
    }

    /**
     * 球员的全部赛季数据（按赛季倒序）
     */
    default Flux<PlayerSeasonStat> findByPlayerId(long playerId) {
        return selectList(LambdaQuery.of(PlayerSeasonStat.class)
                .eq(PlayerSeasonStat::getPlayerId, playerId)
                .orderByDesc(PlayerSeasonStat::getSeason));
    }

    /**
     * 清理指定赛季（同步时整季替换，避免旧数据源行残留）
     */
    @Modifying
    @Query("DELETE FROM player_season_stats WHERE season = :season")
    Mono<Long> deleteBySeason(int season);

    /**
     * 按 (season, player_id) 唯一键 upsert：已存在则更新统计字段，不存在则插入
     */
    @Modifying
    @Query("""
            INSERT INTO player_season_stats (season, player_id, player_name, team, position, games, points,
            rebounds, assists, steals, blocked_shots, three_pointers_made, field_goals_made, field_goals_attempted,
            create_user, update_user, is_deleted)
            VALUES (:#{#row.season}, :#{#row.playerId}, :#{#row.playerName}, :#{#row.team}, :#{#row.position},
            :#{#row.games}, :#{#row.points}, :#{#row.rebounds}, :#{#row.assists}, :#{#row.steals},
            :#{#row.blockedShots}, :#{#row.threePointersMade}, :#{#row.fieldGoalsMade},
            :#{#row.fieldGoalsAttempted}, 'system', 'system', 0)
            ON DUPLICATE KEY UPDATE player_name = :#{#row.playerName}, team = :#{#row.team},
            position = :#{#row.position}, games = :#{#row.games}, points = :#{#row.points},
            rebounds = :#{#row.rebounds}, assists = :#{#row.assists}, steals = :#{#row.steals},
            blocked_shots = :#{#row.blockedShots}, three_pointers_made = :#{#row.threePointersMade},
            field_goals_made = :#{#row.fieldGoalsMade}, field_goals_attempted = :#{#row.fieldGoalsAttempted},
            update_user = 'system', is_deleted = 0
            """)
    Mono<Long> upsert(@Param("row") PlayerSeasonStat row);
}
