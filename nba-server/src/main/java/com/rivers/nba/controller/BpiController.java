package com.rivers.nba.controller;

import com.rivers.core.vo.ResultVO;
import com.rivers.nba.GetBpiReq;
import com.rivers.nba.GetBpiRes;
import com.rivers.nba.service.IBpiService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * ESPN BPI（篮球实力指数）控制器
 *
 * @author rivers
 * @since 2026-11-29
 */
@RestController
@RequestMapping("bpi")
public class BpiController {

    private final IBpiService bpiService;

    public BpiController(IBpiService bpiService) {
        this.bpiService = bpiService;
    }

    /**
     * BPI / 预测 / 季后赛概率；view 为空返回三个维度
     */
    @PostMapping("getBpi")
    public Mono<ResultVO<GetBpiRes>> getBpi(@RequestBody GetBpiReq req) {
        return bpiService.getBpi(req);
    }
}