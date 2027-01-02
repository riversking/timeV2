package com.rivers.approval.repository;

import com.rivers.approval.entity.FlowInstance;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
public interface FlowInstanceRepository extends R2dbcPlusRepository<FlowInstance> {

    /**
     * 根据实例编号查询（未删除）
     */
    default Mono<FlowInstance> findByInstanceNo(String instanceNo) {
        return selectFirst(LambdaQuery.of(FlowInstance.class)
                .eq(FlowInstance::getInstanceNo, instanceNo));
    }



    /**
     * 根据关联业务主键查询运行中的实例
     */
    default Flux<FlowInstance> findRunningByBusinessKey(String businessKey) {
        return selectList(LambdaQuery.of(FlowInstance.class)
                .eq(FlowInstance::getBusinessKey, businessKey)
                .eq(FlowInstance::getStatus, "RUNNING"));
    }

    /**
     * 更新实例状态（用于终止/完成操作）
     */
    @Modifying
    @Query("""
            UPDATE flow_instance
            SET status = :status,
                end_time = :endTime,
                update_user = :operator
            WHERE id = :id
              AND is_deleted = 0
            """)
    Mono<Integer> updateStatus(
            @Param("id") Long id,
            @Param("status") String status,
            @Param("endTime") java.time.LocalDateTime endTime,
            @Param("operator") String operator);

    /**
     * 更新当前活跃节点ID列表（流程推进时用）
     */
    @Modifying
    @Query("""
            UPDATE flow_instance
            SET current_node_ids = :currentNodeIds,
                update_user = :operator
            WHERE id = :id
              AND is_deleted = 0
            """)
    Mono<Integer> updateCurrentNodeIds(
            @Param("id") Long id,
            @Param("currentNodeIds") String currentNodeIds,
            @Param("operator") String operator);

    /**
     * 更新实例变量（全局上下文，JSON字符串）
     */
    @Modifying
    @Query("""
            UPDATE flow_instance
            SET variables = :variables,
                update_user = :operator
            WHERE id = :id
              AND is_deleted = 0
            """)
    Mono<Integer> updateVariables(
            @Param("id") Long id,
            @Param("variables") String variables,
            @Param("operator") String operator);

    /**
     * CAS 更新当前活跃节点ID列表（version 乐观锁，防并行分支 lost update）
     */
    @Modifying
    @Query("""
            UPDATE flow_instance
            SET current_node_ids = :currentNodeIds,
                version = version + 1,
                update_user = :operator
            WHERE id = :id
              AND version = :expectedVersion
              AND is_deleted = 0
            """)
    Mono<Integer> updateCurrentNodeIdsCas(
            @Param("id") Long id,
            @Param("currentNodeIds") String currentNodeIds,
            @Param("expectedVersion") Integer expectedVersion,
            @Param("operator") String operator);

    /**
     * 完成流程实例（CAS：仅 RUNNING 可置为 COMPLETED，防止覆盖 TERMINATED）
     */
    @Modifying
    @Query("""
            UPDATE flow_instance
            SET status = 'COMPLETED',
                end_time = :endTime,
                update_user = :operator
            WHERE id = :id
              AND status = 'RUNNING'
              AND is_deleted = 0
            """)
    Mono<Integer> completeIfRunning(
            @Param("id") Long id,
            @Param("endTime") java.time.LocalDateTime endTime,
            @Param("operator") String operator);

    /**
     * 更新结构化审批结果列（每次任务完成时写入，最后办理者覆盖）
     */
    @Modifying
    @Query("""
            UPDATE flow_instance
            SET approval_result = :result,
                approval_comment = :comment,
                approved_by = :operator,
                update_user = :operator
            WHERE id = :id
              AND is_deleted = 0
            """)
    Mono<Integer> updateApprovalResult(
            @Param("id") Long id,
            @Param("result") String result,
            @Param("comment") String comment,
            @Param("operator") String operator);
}