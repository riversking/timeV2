package com.rivers.approval.repository;

import com.rivers.approval.entity.FlowDefinition;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
public interface FlowDefinitionRepository extends R2dbcPlusRepository<FlowDefinition> {

    /**
     * 根据定义标识查询最新版本（已发布 & 未删除）
     */
    default Mono<FlowDefinition> findLatestPublishedByKey(String key) {
        return selectFirst(LambdaQuery.of(FlowDefinition.class)
                .eq(FlowDefinition::getDefinitionKey, key)
                .eq(FlowDefinition::getStatus, "PUBLISHED")
                .orderByDesc(FlowDefinition::getVersion));
    }

    /**
     * 根据定义标识和版本号精确查询（未删除）
     */
    default Mono<FlowDefinition> findByKeyAndVersion(String key, Integer version) {
        return selectFirst(LambdaQuery.of(FlowDefinition.class)
                .eq(FlowDefinition::getDefinitionKey, key)
                .eq(FlowDefinition::getVersion, version));
    }

    /**
     * 分页查询所有已发布流程定义（按更新时间倒序）
     */
    @Query("""
            SELECT * FROM flow_definition
            WHERE status = :status
              AND is_deleted = 0
            ORDER BY update_time DESC
            LIMIT :size OFFSET :offset
            """)
    Flux<FlowDefinition> findByStatusWithPage(String status, long offset, int size);

    /**
     * 统计指定状态的流程定义数量
     */
    default Mono<Long> countByStatus(String status) {
        return selectCount(LambdaQuery.of(FlowDefinition.class)
                .eq(FlowDefinition::getStatus, status));
    }
}
