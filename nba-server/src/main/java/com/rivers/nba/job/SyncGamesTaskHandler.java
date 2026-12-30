package com.rivers.nba.job;

import com.rivers.core.task.JobResults;

import com.rivers.core.entity.JobParamReq;
import com.rivers.core.task.BusinessTaskHandler;
import com.rivers.nba.SyncGamesByDateReq;
import com.rivers.nba.service.IGameService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * <p>
 * 同步比赛任务处理器：接入 timer-batch 统一调度（Quartz 集群互斥保证多实例下同一时刻仅一次触发），
 * 触发时按滚动窗口重同步比赛数据（美东 -7..+10 天）：上游赛程可能晚发布、或某天任务失败，
 * 只同步当日会留下永久缺口；upsert 幂等写入，重复同步无副作用，可自愈历史缺失与未来赛程变更
 * </p>
 *
 * @author rivers
 * @since 2026-10-10
 */
@Component("syncGamesTask")
@Slf4j
public class SyncGamesTaskHandler extends BusinessTaskHandler {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final ZoneId GAME_ZONE = ZoneId.of("America/New_York");

    private final IGameService gameService;

    public SyncGamesTaskHandler(IGameService gameService) {
        this.gameService = gameService;
    }

    /**
     * 同步当日比赛（timer-batch 按 taskName=syncGamesTask 分发到本方法）
     */
    @Override
    protected void doExecute(JobParamReq jobParamReq) {
        // 比赛日按美国东部日期计算：NBA 比赛北京时间均在美东次日凌晨至中午开赛
        LocalDate today = LocalDate.now(GAME_ZONE);
        int synced = 0;
        for (int offset = -7; offset <= 10; offset++) {
            String gameDay = today.plusDays(offset).format(DATE_FORMATTER);
            try {
                SyncGamesByDateReq req = SyncGamesByDateReq.newBuilder().setDate(gameDay).build();
                JobResults.requireOk(gameService.syncGamesByDate(req).block(Duration.ofMinutes(2)),
                        "同步比赛信息 " + gameDay);
                synced++;
            } catch (Exception e) {
                log.warn("同步比赛信息失败, 比赛日(美东):{} error={}", gameDay, e.toString());
            }
        }
        log.info("同步比赛信息结束, 窗口(美东) {}-{}, 成功 {} 天",
                today.minusDays(7).format(DATE_FORMATTER),
                today.plusDays(10).format(DATE_FORMATTER), synced);
    }
}
