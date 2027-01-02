package com.rivers.nba.repository;

import com.rivers.nba.entity.PlayerBasic;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 球员简档信息表 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
public interface PlayerBasicRepository extends R2dbcPlusRepository<PlayerBasic> {

    @Modifying
    @Query("UPDATE player_basic SET is_deleted = 1 WHERE is_deleted = 0 AND source = :source")
    Mono<Long> logicDeleteBySource(int source);
}
