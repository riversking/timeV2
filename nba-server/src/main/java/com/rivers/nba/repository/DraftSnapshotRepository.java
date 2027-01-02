package com.rivers.nba.repository;

import com.rivers.nba.entity.DraftSnapshot;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface DraftSnapshotRepository extends R2dbcPlusRepository<DraftSnapshot> {

    default Flux<DraftSnapshot> findBySeason(int season) {
        return selectList(LambdaQuery.of(DraftSnapshot.class).eq(DraftSnapshot::getSeason, season));
    }

    default Flux<DraftSnapshot> findBySeasonExcludeAthletes(int season) {
        return selectList(LambdaQuery.of(DraftSnapshot.class)
                .eq(DraftSnapshot::getSeason, season)
                .ne(DraftSnapshot::getSection, "athletes"));
    }

    default Mono<DraftSnapshot> findBySeasonAndSection(int season, String section) {
        return selectFirst(LambdaQuery.of(DraftSnapshot.class)
                .eq(DraftSnapshot::getSeason, season)
                .eq(DraftSnapshot::getSection, section));
    }

    @Query("SELECT DISTINCT season FROM draft_snapshot")
    Flux<Integer> findSeasons();

    @Modifying
    @Query("INSERT INTO draft_snapshot(season, section, payload, update_time)"
            + " VALUES(:season, :section, :payload, NOW())"
            + " ON DUPLICATE KEY UPDATE payload = :payload, update_time = NOW()")
    Mono<Long> upsert(@Param("season") int season,
                      @Param("section") String section,
                      @Param("payload") String payload);
}