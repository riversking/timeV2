package com.rivers.batch.job;

import com.rivers.batch.service.TaskLogSaveService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 批任务日志回收：执行器崩溃或旧版执行器未回报结果时，避免记录永久停留在 RUNNING。
 * 阈值取 12 小时，覆盖最长的历史回填任务。
 */
@Slf4j
@Component
public class TaskLogReconcileJob {

    private static final int STALE_HOURS = 12;

    private final TaskLogSaveService taskLogSaveService;

    public TaskLogReconcileJob(TaskLogSaveService taskLogSaveService) {
        this.taskLogSaveService = taskLogSaveService;
    }

    @Scheduled(fixedDelay = 3600_000L, initialDelay = 600_000L)
    public void reconcile() {
        try {
            taskLogSaveService.failStaleRunning(STALE_HOURS);
        } catch (Exception e) {
            log.error("回收未回报的批任务记录失败", e);
        }
    }
}