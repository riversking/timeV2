package com.rivers.approval.repository;

import com.rivers.approval.entity.FlowTask;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import java.util.List;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
public interface FlowTaskRepository extends R2dbcPlusRepository<FlowTask> {

    /**
     * 根据任务编号查询
     */
    default Mono<FlowTask> findByTaskNo(String taskNo) {
        return selectFirst(LambdaQuery.of(FlowTask.class).eq(FlowTask::getTaskNo, taskNo));
    }

    /**
     * 查询某实例下所有活跃任务
     */
    default Flux<FlowTask> findByInstanceId(Long instanceId) {
        return selectList(LambdaQuery.of(FlowTask.class)
                .eq(FlowTask::getInstanceId, instanceId)
                .orderByAsc(FlowTask::getCreateTime));
    }

    /**
     * 查询节点实例对应的任务（多候选人时一对多）
     */
    default Flux<FlowTask> findByNodeInstanceId(Long nodeInstanceId) {
        return selectList(LambdaQuery.of(FlowTask.class)
                .eq(FlowTask::getNodeInstanceId, nodeInstanceId));
    }



    /**
     * 统计某人的待办/待认领数量
     */
    default Mono<Long> countPendingByUser(String userId) {
        return selectCount(LambdaQuery.of(FlowTask.class)
                .eq(FlowTask::getAssignee, userId)
                .in(FlowTask::getStatus, List.of("PENDING", "CLAIMED")));
    }

    /**
     * 按实例ID和状态统计任务数
     */
    default Mono<Long> countByInstanceIdAndStatus(Long instanceId, String status) {
        return selectCount(LambdaQuery.of(FlowTask.class)
                .eq(FlowTask::getInstanceId, instanceId)
                .eq(FlowTask::getStatus, status));
    }

    // ========== 任务操作（CAS 标记 → 归档 → 物理删除，三步由 Service 事务编排） ==========

    /**
     * 认领任务（PENDING → CLAIMED，仅 CLAIM 模式，assignee 指向自己即具备认领资格）
     */
    @Modifying
    @Query("""
            UPDATE flow_task
            SET status = 'CLAIMED',
                claimed_time = NOW(),
                update_user = :userId
            WHERE id = :id
              AND status = 'PENDING'
              AND task_mode = 'CLAIM'
              AND assignee = :userId
              AND is_deleted = 0
            """)
    Mono<Integer> claim(@Param("id") Long id, @Param("userId") String userId);

    /**
     * 认领/或签成功后清理同节点实例的其他候选行
     */
    @Modifying
    @Query("""
            DELETE FROM flow_task
            WHERE node_instance_id = :nodeInstanceId
              AND status = 'PENDING'
              AND id <> :claimedId
              AND is_deleted = 0
            """)
    Mono<Integer> deleteOtherPending(@Param("nodeInstanceId") Long nodeInstanceId,
                                     @Param("claimedId") Long claimedId);

    /**
     * 退回/拒绝收尾：作废本节点全部剩余活跃行（WAITING/PENDING/CLAIMED）。
     * 退回重审模式下节点将整体重跑，未轮到的顺位/候选不得继续办理；
     * 被作废行从未被办理，与 ANY_ONE 的 deleteOtherPending 一致直接物理删除（不归档）。
     */
    @Modifying
    @Query("""
            DELETE FROM flow_task
            WHERE node_instance_id = :nodeInstanceId
              AND status IN ('PENDING', 'CLAIMED', 'WAITING')
              AND is_deleted = 0
            """)
    Mono<Integer> deleteActiveByNodeInstanceId(@Param("nodeInstanceId") Long nodeInstanceId);

    /**
     * 完成任务标记（CLAIMED → COMPLETED，仅需领单模式，只有认领人能完成）
     */
    @Modifying
    @Query("""
            UPDATE flow_task
            SET status = 'COMPLETED',
                update_user = :userId
            WHERE id = :id
              AND status = 'CLAIMED'
              AND assignee = :userId
              AND is_deleted = 0
            """)
    Mono<Integer> completeTask(@Param("id") Long id, @Param("userId") String userId);

    /**
     * 无需领单直接完成（PENDING → COMPLETED，ANY_ONE/ALL/SEQUENTIAL 模式）
     */
    @Modifying
    @Query("""
            UPDATE flow_task
            SET status = 'COMPLETED',
                update_user = :userId
            WHERE id = :id
              AND status = 'PENDING'
              AND assignee = :userId
              AND is_deleted = 0
            """)
    Mono<Integer> completeNoClaim(@Param("id") Long id, @Param("userId") String userId);

    /**
     * 统计节点实例剩余活跃任务（PENDING / CLAIMED）。
     * 事务提交后当前读调用：0 表示节点全部办理完成，可推进。
     */
    default Mono<Long> countActiveByNodeInstanceId(Long nodeInstanceId) {
        return selectCount(LambdaQuery.of(FlowTask.class)
                .eq(FlowTask::getNodeInstanceId, nodeInstanceId)
                .in(FlowTask::getStatus, List.of("PENDING", "CLAIMED")));
    }

    /**
     * 串签：激活下一顺位（WAITING → PENDING），返回 0 表示没有下一顺位
     */
    @Modifying
    @Query("""
            UPDATE flow_task
            SET status = 'PENDING',
                update_user = 'SYSTEM'
            WHERE node_instance_id = :nodeInstanceId
              AND seq = :nextSeq
              AND status = 'WAITING'
              AND is_deleted = 0
            """)
    Mono<Integer> activateNextWaiting(@Param("nodeInstanceId") Long nodeInstanceId,
                                      @Param("nextSeq") int nextSeq);

    /**
     * 取消任务标记
     */
    @Modifying
    @Query("""
            UPDATE flow_task
            SET status = 'CANCELLED',
                update_user = :operator
            WHERE id = :id
              AND status IN ('PENDING', 'CLAIMED')
              AND is_deleted = 0
            """)
    Mono<Integer> cancelTask(@Param("id") Long id, @Param("operator") String operator);

    /**
     * 转出标记（CLAIMED → TRANSFERRED，只有认领人能转交）
     */
    @Modifying
    @Query("""
            UPDATE flow_task
            SET status = 'TRANSFERRED',
                update_user = :operator
            WHERE id = :id
              AND status = 'CLAIMED'
              AND assignee = :operator
              AND is_deleted = 0
            """)
    Mono<Integer> transferOut(@Param("id") Long id, @Param("operator") String operator);

    /**
     * 归档后物理删除待办行（status 条件防误删）
     */
    @Modifying
    @Query("""
            DELETE FROM flow_task
            WHERE id = :id AND status = :status
            AND is_deleted = 0
            """)
    Mono<Integer> deleteByIdAndStatus(@Param("id") Long id, @Param("status") String status);

    /**
     * 实例终止：冻结全部活跃任务（CAS 标记，后续归档删除）
     */
    @Modifying
    @Query("""
            UPDATE flow_task
            SET status = 'CANCELLED',
                update_user = :operator
            WHERE instance_id = :instanceId
              AND status IN ('PENDING', 'CLAIMED', 'WAITING')
              AND is_deleted = 0
            """)
    Mono<Integer> cancelActiveByInstanceId(@Param("instanceId") Long instanceId,
                                           @Param("operator") String operator);

    /**
     * 实例终止：归档后批量物理删除
     */
    @Modifying
    @Query("""
            DELETE FROM flow_task
            WHERE instance_id = :instanceId AND status = 'CANCELLED' AND is_deleted = 0
            """)
    Mono<Integer> deleteCancelledByInstanceId(@Param("instanceId") Long instanceId);
}