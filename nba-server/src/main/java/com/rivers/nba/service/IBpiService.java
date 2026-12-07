package com.rivers.nba.service;

import com.rivers.core.vo.ResultVO;
import com.rivers.nba.GetBpiReq;
import com.rivers.nba.GetBpiRes;
import reactor.core.publisher.Mono;

/**
 * ESPN BPI（bpi / projections / playoffs）查询服务
 *
 * @author rivers
 * @since 2026-11-29
 */
public interface IBpiService {

    /**
     * BPI 三个维度：view 为空返回全部，可传 bpi/projections/playoffs 过滤
     */
    Mono<ResultVO<GetBpiRes>> getBpi(GetBpiReq req);
}