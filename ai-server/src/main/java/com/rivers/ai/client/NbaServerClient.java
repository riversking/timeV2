package com.rivers.ai.client;

import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * nba-server 声明式 HTTP 客户端（Spring {@code @HttpExchange}）。
 * <p>
 * url 直接使用服务名 http://nba-server，由 @LoadBalanced WebClient + Nacos 服务发现解析实例；
 * 服务端 GatewaySecretFilter 要求携带 X-Gateway-Secret（在 AiHttpClientConfig 中统一注入）。
 * <p>
 * 返回原始 JSON 文本，直接交给大模型作为工具结果，避免 proto 类型编解码耦合。
 */
@HttpExchange(url = "http://nba-server")
public interface NbaServerClient {

    @PostExchange("/game/getRecentGames")
    Mono<String> getRecentGames(@RequestBody Map<String, Object> body);

    @PostExchange("/game/getGameCalendar")
    Mono<String> getGameCalendar(@RequestBody Map<String, Object> body);

    @PostExchange("/game/getGameDetail")
    Mono<String> getGameDetail(@RequestBody Map<String, Object> body);

    @PostExchange("/game/getGamePage")
    Mono<String> getGamePage(@RequestBody Map<String, Object> body);

    @PostExchange("/ranking/getTeamStandings")
    Mono<String> getTeamStandings(@RequestBody Map<String, Object> body);

    @PostExchange("/ranking/getPlayerStatLeaders")
    Mono<String> getPlayerStatLeaders(@RequestBody Map<String, Object> body);

    @PostExchange("/player/getPlayerPage")
    Mono<String> searchPlayers(@RequestBody Map<String, Object> body);

    @PostExchange("/player/getPlayerDetail")
    Mono<String> getPlayerDetail(@RequestBody Map<String, Object> body);

    @PostExchange("/player/getPlayerSeasonStats")
    Mono<String> getPlayerSeasonStats(@RequestBody Map<String, Object> body);

    @PostExchange("/team/getTeamSeasonStats")
    Mono<String> getTeamSeasonStats(@RequestBody Map<String, Object> body);

    @PostExchange("/team/getTeamPage")
    Mono<String> getTeamPage(@RequestBody Map<String, Object> body);

    @PostExchange("/season/getCurrentSeason")
    Mono<String> getCurrentSeason(@RequestBody Map<String, Object> body);

    @PostExchange("/transaction/getEspnTeams")
    Mono<String> getEspnTeams(@RequestBody Map<String, Object> body);

    @PostExchange("/transaction/getEspnTransactionPage")
    Mono<String> getEspnTransactionPage(@RequestBody Map<String, Object> body);

    @PostExchange("/news/getNews")
    Mono<String> getNews(@RequestBody Map<String, Object> body);

    @PostExchange("/news/getNewsDetail")
    Mono<String> getNewsDetail(@RequestBody Map<String, Object> body);
}