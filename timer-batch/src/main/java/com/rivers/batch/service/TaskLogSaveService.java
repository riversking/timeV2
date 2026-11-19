package com.rivers.batch.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.rivers.batch.entity.TaskExecuteLog;
import com.rivers.batch.mapper.TaskExecuteLogMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
public class TaskLogSaveService {

    private static final String STATUS_RUNNING = "RUNNING";

    private static final int MAX_ERROR_MSG_LEN = 2000;

    private final TaskExecuteLogMapper taskExecuteLogMapper;

    public TaskLogSaveService(TaskExecuteLogMapper taskExecuteLogMapper) {
        this.taskExecuteLogMapper = taskExecuteLogMapper;
    }

    /**
     * 同步落库：必须在分发前完成，保证执行端回报结果时记录已存在。
     * 独立事务：步骤失败时 Spring Batch 会回滚步骤事务，日志不能被一起回滚
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveSync(TaskExecuteLog entity) {
        taskExecuteLogMapper.insert(entity);
    }

    @Async("taskLogExecutor")
    public void saveAsync(TaskExecuteLog entity) {
        try {
            taskExecuteLogMapper.insert(entity);
        } catch (Exception e) {
            log.error("Failed to save task execution log for task: {}", entity.getTaskName(), e);
        }
    }

    /**
     * 执行端回报真实结果：SUCCESS / FAILED，并补写实际耗时（独立事务，不受批次步骤回滚影响）
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateResult(String executionId, boolean success, String errorMsg, long executeTime) {
        LambdaUpdateWrapper<TaskExecuteLog> update = new LambdaUpdateWrapper<TaskExecuteLog>()
                .eq(TaskExecuteLog::getExecutionId, executionId)
                .set(TaskExecuteLog::getStatus, success ? "SUCCESS" : "FAILED")
                .set(TaskExecuteLog::getErrorMsg, truncate(errorMsg))
                .set(TaskExecuteLog::getExecuteTime, executeTime);
        int rows = taskExecuteLogMapper.update(null, update);
        if (rows == 0) {
            log.warn("任务结果回报未命中记录: executionId={}", executionId);
        }
    }

    /**
     * 回收长期未回报结果的 RUNNING 记录（执行器崩溃/旧版执行器），避免监控永久卡在运行中
     */
    public int failStaleRunning(int staleHours) {
        LocalDateTime deadline = LocalDateTime.now().minusHours(staleHours);
        LambdaUpdateWrapper<TaskExecuteLog> update = new LambdaUpdateWrapper<TaskExecuteLog>()
                .eq(TaskExecuteLog::getStatus, STATUS_RUNNING)
                .lt(TaskExecuteLog::getCreateTime, deadline)
                .set(TaskExecuteLog::getStatus, "FAILED")
                .set(TaskExecuteLog::getErrorMsg, "执行结果未回报（超过" + staleHours + "小时）");
        int rows = taskExecuteLogMapper.update(null, update);
        if (rows > 0) {
            log.warn("回收未回报的批任务记录: {} 条", rows);
        }
        return rows;
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= MAX_ERROR_MSG_LEN ? message : message.substring(0, MAX_ERROR_MSG_LEN);
    }
}