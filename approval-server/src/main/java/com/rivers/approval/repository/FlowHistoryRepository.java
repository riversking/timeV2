package com.rivers.approval.repository;

import com.rivers.approval.entity.FlowHistory;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

@Repository
public interface FlowHistoryRepository extends R2dbcPlusRepository<FlowHistory> {

    /**
     * 查询某实例的完整历史链路（按时间正序）
     */
    default Flux<FlowHistory> findByInstanceId(Long instanceId) {
        return selectList(LambdaQuery.of(FlowHistory.class)
                .eq(FlowHistory::getInstanceId, instanceId)
                .orderByAsc(FlowHistory::getCreateTime));
    }

    /**
     * 查询某实例指定事件类型的记录
     */
    default Flux<FlowHistory> findByInstanceIdAndEventType(Long instanceId, String eventType) {
        return selectList(LambdaQuery.of(FlowHistory.class)
                .eq(FlowHistory::getInstanceId, instanceId)
                .eq(FlowHistory::getEventType, eventType)
                .orderByAsc(FlowHistory::getCreateTime));
    }

    /**
     * 查询某任务的所有历史（审批流转记录）
     */
    default Flux<FlowHistory> findByTaskId(Long taskId) {
        return selectList(LambdaQuery.of(FlowHistory.class)
                .eq(FlowHistory::getTaskId, taskId)
                .orderByAsc(FlowHistory::getCreateTime));
    }

}
