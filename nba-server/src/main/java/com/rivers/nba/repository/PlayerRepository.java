package com.rivers.nba.repository;

import com.rivers.nba.entity.TimerPlayer;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 球员信息表 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
public interface PlayerRepository extends R2dbcPlusRepository<TimerPlayer> {

    /**
     * 分页查询（过滤逻辑删除，按球员全称模糊匹配；teamId 为 0 时不限球队）
     */
    @Query("SELECT * FROM player WHERE is_deleted = 0 AND draft_kings_name LIKE CONCAT('%', :name, '%') AND (:teamId = 0 OR team_id = :teamId) ORDER BY id LIMIT :limit OFFSET :offset")
    Flux<TimerPlayer> pageByName(String name, int teamId, int limit, long offset);

    /**
     * 分页总数（过滤逻辑删除；teamId 为 0 时不限球队）
     */
    @Query("SELECT COUNT(*) FROM player WHERE is_deleted = 0 AND draft_kings_name LIKE CONCAT('%', :name, '%') AND (:teamId = 0 OR team_id = :teamId)")
    Mono<Long> countByName(String name, int teamId);

    /**
     * 按球员ID查询单条（过滤逻辑删除）
     */
    default Mono<TimerPlayer> findByPlayerId(long playerId) {
        return selectFirst(LambdaQuery.of(TimerPlayer.class)
                .eq(TimerPlayer::getPlayerId, playerId));
    }

    /**
     * 按球员ID查询最新头像地址（同一球员可能有多条同步记录，取最新一条）
     */
    @Query("SELECT photo_url FROM player WHERE player_id = :playerId AND is_deleted = 0 AND photo_url IS NOT NULL AND photo_url <> '' ORDER BY id DESC LIMIT 1")
    Mono<String> photoByPlayerId(long playerId);

    /**
     * 全部有效球员（排行按姓名映射库内球员ID，同一球员可能有多条同步记录）
     */
    default Flux<TimerPlayer> findAllActive() {
        return selectList(LambdaQuery.of(TimerPlayer.class));
    }

    /**
     * 逻辑删除全表（is_deleted 置 1，与存量 MyBatis @TableLogic 语义对齐）
     */
    @Modifying
    @Query("UPDATE player SET is_deleted = 1 WHERE is_deleted = 0")
    Mono<Long> logicDeleteAll();
}
