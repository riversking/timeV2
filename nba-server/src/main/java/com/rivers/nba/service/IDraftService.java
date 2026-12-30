package com.rivers.nba.service;

import com.rivers.core.vo.ResultVO;
import com.rivers.nba.GetDraftAthleteRes;
import com.rivers.nba.GetDraftPageRes;
import com.rivers.nba.GetDraftSeasonsRes;
import reactor.core.publisher.Mono;

public interface IDraftService {

    /**
     * 选秀页数据：读库优先，缺分区时回源 ESPN 并入库后返回；season 为空取当前届
     */
    Mono<ResultVO<GetDraftPageRes>> getDraftPage(Integer season);

    /**
     * 可选届次列表（含是否已入库），用于轮次页年份切换
     */
    Mono<ResultVO<GetDraftSeasonsRes>> getDraftSeasons();

    /**
     * 球员选秀资料（点击轮次签位时按需从 ESPN 获取）
     */
    Mono<ResultVO<GetDraftAthleteRes>> getDraftAthlete(Integer season, String athleteId);

    /**
     * 主动同步（定时任务 / 手动触发）
     */
    Mono<ResultVO<Void>> syncDraft();
}
