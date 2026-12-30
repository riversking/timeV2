package com.rivers.nba.controller;

import com.rivers.core.vo.ResultVO;
import com.rivers.nba.GetDraftAthleteReq;
import com.rivers.nba.GetDraftAthleteRes;
import com.rivers.nba.GetDraftPageReq;
import com.rivers.nba.GetDraftPageRes;
import com.rivers.nba.GetDraftSeasonsRes;
import com.rivers.nba.service.IDraftService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * NBA 选秀：读库优先，缺失时回源 ESPN 并入库
 */
@RestController
@RequestMapping("draft")
public class DraftController {

    private final IDraftService draftService;

    public DraftController(IDraftService draftService) {
        this.draftService = draftService;
    }

    @PostMapping("getDraftPage")
    public Mono<ResultVO<GetDraftPageRes>> getDraftPage(
            @RequestBody(required = false) GetDraftPageReq req) {
        return draftService.getDraftPage(req == null ? null : req.getSeason());
    }

    @PostMapping("getDraftSeasons")
    public Mono<ResultVO<GetDraftSeasonsRes>> getDraftSeasons() {
        return draftService.getDraftSeasons();
    }

    @PostMapping("getDraftAthlete")
    public Mono<ResultVO<GetDraftAthleteRes>> getDraftAthlete(
            @RequestBody(required = false) GetDraftAthleteReq req) {
        return draftService.getDraftAthlete(req == null ? null : req.getSeason(),
                req == null ? null : req.getAthleteId());
    }

    @PostMapping("syncDraft")
    public Mono<ResultVO<Void>> syncDraft() {
        return draftService.syncDraft();
    }
}
