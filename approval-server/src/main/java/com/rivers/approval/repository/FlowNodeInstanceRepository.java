package com.rivers.approval.repository;

import com.rivers.approval.entity.FlowNodeInstance;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
public interface FlowNodeInstanceRepository extends R2dbcPlusRepository<FlowNodeInstance> {

    /**
     * 查询某实例下所有节点实例（按开始时间排序）
     */
    default Flux<FlowNodeInstance> findByInstanceId(Long instanceId) {
        return selectList(LambdaQuery.of(FlowNodeInstance.class)
                .eq(FlowNodeInstance::getInstanceId, instanceId)
                .orderByAsc(FlowNodeInstance::getStartTime));
    }

    /**
     * 查询某实例下指定状态的节点实例
     */
    default Flux<FlowNodeInstance> findByInstanceIdAndStatus(Long instanceId, String status) {
        return selectList(LambdaQuery.of(FlowNodeInstance.class)
                .eq(FlowNodeInstance::getInstanceId, instanceId)
                .eq(FlowNodeInstance::getStatus, status));
    }

    /**
     * 查询某实例下指定节点ID的节点实例（同节点可能因退回产生多条，取最新）
     */
    default Mono<FlowNodeInstance> findLatestByInstanceIdAndNodeId(Long instanceId, String nodeId) {
        return selectFirst(LambdaQuery.of(FlowNodeInstance.class)
                .eq(FlowNodeInstance::getInstanceId, instanceId)
                .eq(FlowNodeInstance::getNodeId, nodeId)
                .orderByDesc(FlowNodeInstance::getCreateTime));
    }

    /**
     * 查询某实例下当前活跃的节点实例（状态为 ACTIVE 或 PENDING）
     */
    default Flux<FlowNodeInstance> findActiveByInstanceId(Long instanceId) {
        return selectList(LambdaQuery.of(FlowNodeInstance.class)
                .eq(FlowNodeInstance::getInstanceId, instanceId)
                .in(FlowNodeInstance::getStatus, java.util.List.of("ACTIVE", "PENDING")));
    }

    /**
     * 查询并行网关 Fork 产生的子分支节点
     */
    default Flux<FlowNodeInstance> findByParentNodeInstanceId(Long parentNodeInstanceId) {
        return selectList(LambdaQuery.of(FlowNodeInstance.class)
                .eq(FlowNodeInstance::getParentNodeInstanceId, parentNodeInstanceId));
    }


    default Mono<FlowNodeInstance> findActiveByInstanceIdAndNodeId(Long instanceId, String nodeId) {
        return selectFirst(LambdaQuery.of(FlowNodeInstance.class)
                .eq(FlowNodeInstance::getInstanceId, instanceId)
                .eq(FlowNodeInstance::getNodeId, nodeId)
                .eq(FlowNodeInstance::getStatus, "ACTIVE")
                .orderByAsc(FlowNodeInstance::getCreateTime));
    }

    /**
     * 更新节点状态
     * AND status = 'ACTIVE' 作为乐观锁：并发分支完成同一 Join 节点时，
     * 只有第一个成功者拿到 rows=1 并发布推进事件
     */
    @Modifying
    @Query("""
            UPDATE flow_node_instance
            SET status = :status,
                output_variables = :outputVariables,
                end_time = :endTime,
                update_user = :operator
            WHERE id = :id
              AND status = 'ACTIVE'
              AND is_deleted = 0
            """)
    Mono<Integer> updateNodeStatus(
            @Param("id") Long id,
            @Param("status") String status,
            @Param("outputVariables") String outputVariables,
            @Param("endTime") java.time.LocalDateTime endTime,
            @Param("operator") String operator);

    /**
     * 递增 Join 计数（原子操作，用于并行网关 Join 节点）
     */
    @Modifying
    @Query("""
            UPDATE flow_node_instance
            SET join_count = join_count + 1
            WHERE id = :id
              AND is_deleted = 0
            """)
    Mono<Integer> incrementJoinCount(@Param("id") Long id);

    /**
     * 查询 Join 节点当前计数信息（判断是否所有分支已到达）
     */
    default Mono<FlowNodeInstance> findJoinCountById(Long id) {
        return selectFirst(LambdaQuery.of(FlowNodeInstance.class)
                .eq(FlowNodeInstance::getId, id));
    }


}