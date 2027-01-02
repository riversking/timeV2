package com.rivers.nba.repository;

import com.rivers.nba.entity.CurrentSeason;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 当前赛季信息表 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
public interface CurrentSeasonRepository extends R2dbcPlusRepository<CurrentSeason> {

    default Mono<CurrentSeason> findActive() {
        return selectFirst(LambdaQuery.of(CurrentSeason.class).orderByDesc(CurrentSeason::getId));
    }

    default Mono<Long> countActive() {
        return selectCount(LambdaQuery.of(CurrentSeason.class));
    }

    @Query("SELECT * FROM current_season WHERE is_deleted = 0 ORDER BY id DESC LIMIT :limit OFFSET :offset")
    Flux<CurrentSeason> pageAll(int limit, long offset);

    @Modifying
    @Query("UPDATE current_season SET is_deleted = 1 WHERE is_deleted = 0")
    Mono<Long> logicDeleteAll();
}
