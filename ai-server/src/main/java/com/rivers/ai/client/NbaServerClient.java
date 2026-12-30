package com.rivers.ai.client;

import com.rivers.core.vo.ResultVO;
import com.rivers.nba.GetCurrentSeasonRes;
import com.rivers.nba.GetEspnTransactionTeamsRes;
import com.rivers.nba.GetEspnTransactionsReq;
import com.rivers.nba.GetEspnTransactionsRes;
import com.rivers.nba.GetGameCalendarReq;
import com.rivers.nba.GetGameCalendarRes;
import com.rivers.nba.GetGameDetailReq;
import com.rivers.nba.GetGameDetailRes;
import com.rivers.nba.GetGamesReq;
import com.rivers.nba.GetGamesRes;
import com.rivers.nba.GetNewsDetailReq;
import com.rivers.nba.GetNewsDetailRes;
import com.rivers.nba.GetNewsReq;
import com.rivers.nba.GetNewsRes;
import com.rivers.nba.GetPlayerDetailReq;
import com.rivers.nba.GetPlayerDetailRes;
import com.rivers.nba.GetPlayerSeasonStatsReq;
import com.rivers.nba.GetPlayerSeasonStatsRes;
import com.rivers.nba.GetPlayerStatLeadersReq;
import com.rivers.nba.GetPlayerStatLeadersRes;
import com.rivers.nba.GetPlayersReq;
import com.rivers.nba.GetPlayersRes;
import com.rivers.nba.GetTeamSeasonStatsReq;
import com.rivers.nba.GetTeamSeasonStatsRes;
import com.rivers.nba.GetTeamStandingsReq;
import com.rivers.nba.GetTeamStandingsRes;
import com.rivers.nba.GetTeamsReq;
import com.rivers.nba.GetTeamsRes;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import reactor.core.publisher.Mono;

/**
 * nba-server 声明式 HTTP 客户端（Spring {@code @HttpExchange}）。
 * <p>
 * 请求/响应体直接使用 proto 类型；客户端编解码器由 {@code AiHttpClientConfig}
 * 挂载 ProtobufModule（rivers-core 客户端默认 codec 无 proto 支持）。
 */
@HttpExchange(url = "http://nba-server")
public interface NbaServerClient {

    @PostExchange("/game/getRecentGames")
    Mono<ResultVO<GetGamesRes>> getRecentGames();

    @PostExchange("/game/getGameCalendar")
    Mono<ResultVO<GetGameCalendarRes>> getGameCalendar(@RequestBody GetGameCalendarReq req);

    @PostExchange("/game/getGameDetail")
    Mono<ResultVO<GetGameDetailRes>> getGameDetail(@RequestBody GetGameDetailReq req);

    @PostExchange("/game/getGamePage")
    Mono<ResultVO<GetGamesRes>> getGamePage(@RequestBody GetGamesReq req);

    @PostExchange("/ranking/getTeamStandings")
    Mono<ResultVO<GetTeamStandingsRes>> getTeamStandings(@RequestBody GetTeamStandingsReq req);

    @PostExchange("/ranking/getPlayerStatLeaders")
    Mono<ResultVO<GetPlayerStatLeadersRes>> getPlayerStatLeaders(@RequestBody GetPlayerStatLeadersReq req);

    @PostExchange("/team/getTeamSeasonStats")
    Mono<ResultVO<GetTeamSeasonStatsRes>> getTeamSeasonStats(@RequestBody GetTeamSeasonStatsReq req);

    @PostExchange("/team/getTeamPage")
    Mono<ResultVO<GetTeamsRes>> getTeamPage(@RequestBody GetTeamsReq req);

    @PostExchange("/season/getCurrentSeason")
    Mono<ResultVO<GetCurrentSeasonRes>> getCurrentSeason();

    @PostExchange("/transaction/getEspnTeams")
    Mono<ResultVO<GetEspnTransactionTeamsRes>> getEspnTeams();

    @PostExchange("/transaction/getEspnTransactionPage")
    Mono<ResultVO<GetEspnTransactionsRes>> getEspnTransactionPage(@RequestBody GetEspnTransactionsReq req);

    @PostExchange("/player/getPlayerPage")
    Mono<ResultVO<GetPlayersRes>> getPlayerPage(@RequestBody GetPlayersReq req);

    @PostExchange("/player/getPlayerDetail")
    Mono<ResultVO<GetPlayerDetailRes>> getPlayerDetail(@RequestBody GetPlayerDetailReq req);

    @PostExchange("/player/getPlayerSeasonStats")
    Mono<ResultVO<GetPlayerSeasonStatsRes>> getPlayerSeasonStats(@RequestBody GetPlayerSeasonStatsReq req);

    @PostExchange("/news/getNews")
    Mono<ResultVO<GetNewsRes>> getNews(@RequestBody GetNewsReq req);

    @PostExchange("/news/getNewsDetail")
    Mono<ResultVO<GetNewsDetailRes>> getNewsDetail(@RequestBody GetNewsDetailReq req);
}