package com.rivers.nba.job;

import com.rivers.core.task.JobResults;

import com.rivers.core.entity.JobParamReq;
import com.rivers.core.task.BusinessTaskHandler;
import com.rivers.nba.service.IDraftService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 选秀数据同步任务：timer-batch 按 taskName=syncDraftTask 分发到本方法。
 * 建议每天多次执行（如每 6 小时），保证 ESPN 选秀数据（轮次/球队/待选/资讯）及时入库。
 */
@Component("syncDraftTask")
@Slf4j
public class SyncDraftTaskHandler extends BusinessTaskHandler {

    private final IDraftService draftService;

    public SyncDraftTaskHandler(IDraftService draftService) {
        this.draftService = draftService;
    }

    @Override
    protected void doExecute(JobParamReq jobParamReq) {
        JobResults.requireOk(draftService.syncDraft().block(Duration.ofMinutes(2)), "同步选秀数据");
        log.info("选秀数据同步任务完成");
    }
}