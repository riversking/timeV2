package com.rivers.nba.job;

import com.rivers.core.entity.JobParamReq;
import com.rivers.core.task.BusinessTaskHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * <p>
 * 比赛详情同步任务处理器：接入 timer-batch 统一调度（Quartz 集群互斥保证多实例下同一时刻仅一次触发），
 * 触发时同步美东今日/昨日的每节比分与球员数据表入库
 * </p>
 *
 * @author rivers
 * @since 2026-11-06
 */
@Component("syncGameDetailTask")
@Slf4j
public class SyncGameDetailTaskHandler extends BusinessTaskHandler {

    private final GameDetailSyncJob gameDetailSyncJob;

    public SyncGameDetailTaskHandler(GameDetailSyncJob gameDetailSyncJob) {
        this.gameDetailSyncJob = gameDetailSyncJob;
    }

    @Override
    protected void doExecute(JobParamReq jobParamReq) {
        log.info("timer-batch 触发比赛详情同步任务");
        gameDetailSyncJob.syncActiveDays();
    }
}
