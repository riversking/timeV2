package com.rivers.nba.repository;

import com.rivers.nba.entity.DraftSnapshot;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface DraftSnapshotRepository extends ReactiveCrudRepository<DraftSnapshot, Long> {

    @Query("SELECT * FROM draft_snapshot WHERE season = :season")
    Flux<DraftSnapshot> findBySeason(@Param("season") int season);

    @Query("SELECT * FROM draft_snapshot WHERE season = :season AND section <> 'athletes'")
    Flux<DraftSnapshot> findBySeasonExcludeAthletes(@Param("season") int season);

    @Query("SELECT * FROM draft_snapshot WHERE season = :season AND section = :section")
    Mono<DraftSnapshot> findBySeasonAndSection(@Param("season") int season, @Param("section") String section);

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