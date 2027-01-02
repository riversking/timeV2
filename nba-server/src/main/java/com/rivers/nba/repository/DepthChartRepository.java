package com.rivers.nba.repository;

import com.rivers.nba.entity.DepthChart;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 阵容深度表 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
public interface DepthChartRepository extends R2dbcPlusRepository<DepthChart> {

    @Modifying
    @Query("UPDATE depth_chart SET is_deleted = 1 WHERE is_deleted = 0")
    Mono<Long> logicDeleteAll();
}
