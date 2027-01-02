package com.rivers.nba.client;

import com.rivers.core.client.WebClientUtil;
import com.rivers.nba.support.EspnScoreboardParser;
import com.rivers.core.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * <p>
 * ESPN 公开计分板客户端：免密钥、无配额（SportsData 按调用计配额，高频拉取不可持续）。
 * dates 按美东比赛日归档；库内 gameId 属 SportsData 体系与 ESPN event.id 不同源，
 * 对阵统一以「美东比赛日 + 主客队缩写」为匹配键，两端的缩写差异经内置映射归一
 * </p>
 *
 * @author rivers
 * @since 2026-10-16
 */
@Slf4j
@Component
public class EspnScoreboardClient {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final ZoneId GAME_ZONE = ZoneId.of("America/New_York");

    private static final String SCOREBOARD_URL =
            "https://site.api.espn.com/apis/site/v2/sports/basketball/nba/scoreboard?dates=";

    /**
     * 单场比赛概要接口（球员技术统计等 scoreboard 没有的明细，按 ESPN event.id 查询）
     */
    private static final String SUMMARY_URL =
            "https://site.api.espn.com/apis/site/v2/sports/basketball/nba/summary?event=";

    /**
     * ESPN 与库内（SportsData 缩写体系）不一致的球队缩写映射，其余缩写两端相同
     */
    private static final Map<String, String> ESPN_TO_DB_TEAM = Map.of(
            "WSH", "WAS",
            "UTAH", "UTA",
            "PHX", "PHO");

    /**
     * 比分无意义的状态（比赛未实际进行，ESPN 可能返回 0 分，按 null 处理）
     */
    private static final Set<String> NO_SCORE_STATUSES = Set.of("Postponed", "Canceled");

    private final WebClientUtil webClientUtil;

    public EspnScoreboardClient(WebClientUtil webClientUtil) {
        this.webClientUtil = webClientUtil;
    }

    /**
     * 拉取指定美东比赛日的比赛（失败按空列表处理，调用方自行决定降级策略）
     */
    public Mono<List<EspnGame>> fetchGames(String etDate) {
        return webClientUtil.get(SCOREBOARD_URL + etDate.replace("-", ""))
                .map(EspnScoreboardParser::parseGames)
                .onErrorResume(e -> {
                    log.warn("ESPN 计分板拉取失败: date={}, error={}", etDate, e.getMessage());
                    return Mono.just(List.of());
                });
    }

    /**
     * 拉取单场比赛详情（每节比分取计分板、球员技术统计取概要接口）。
     * 计分板按比赛日归档，先用匹配键定位 ESPN 比赛；概要接口失败时仍返回每节比分与空数据表，
     * 未匹配到 ESPN 比赛（如全明星赛）返回空
     */
    public Mono<EspnGameDetail> fetchGameDetail(LocalDate day, String awayTeam, String homeTeam) {
        String key = matchKey(day, awayTeam, homeTeam);
        return fetchGames(day.format(DATE_FORMATTER))
                .flatMap(games -> games.stream()
                        .filter(game -> key.equals(game.matchKey()))
                        .findFirst()
                        .map(this::fetchSummary)
                        .orElseGet(Mono::empty));
    }

    /**
     * 拉取指定美东比赛日全部比赛详情（含未开赛/进行中：一次计分板 + 逐场概要并发 8 路，
     * 失败按空数据表返回，详情同步任务专用）
     */
    public Mono<List<EspnGameDetail>> fetchDayDetails(String etDate) {
        return fetchGames(etDate)
                .flatMapMany(Flux::fromIterable)
                .filter(game -> StringUtils.isNotBlank(game.eventId()))
                .flatMap(this::fetchSummary, 8)
                .collectList();
    }

    /**
     * 只拉取指定比赛日中目标比赛的详情（一次计分板 + 仅对目标比赛并发拉概要）。
     * 详情同步任务使用：避免为当天未开赛/已最终落库的比赛重复请求概要接口。
     */
    public Mono<List<EspnGameDetail>> fetchDetailsFor(String etDate, Set<String> matchKeys) {
        if (matchKeys == null || matchKeys.isEmpty()) {
            return Mono.just(List.of());
        }
        return fetchGames(etDate)
                .flatMapMany(Flux::fromIterable)
                .filter(game -> matchKeys.contains(game.matchKey()))
                .filter(game -> StringUtils.isNotBlank(game.eventId()))
                .flatMap(this::fetchSummary, 8)
                .collectList();
    }

    /**
     * 拉取指定美东比赛日全部完赛比赛的球员数据表（概要接口逐场调用，并发 8 路；
     * 单场概要失败按空数据表返回，不阻断其余比赛）
     */
    public Mono<List<EspnGameDetail>> fetchDayBoxes(String etDate) {
        return fetchGames(etDate)
                .flatMapMany(Flux::fromIterable)
                .filter(game -> game.closed() && StringUtils.isNotBlank(game.eventId()))
                .flatMap(this::fetchSummary, 8)
                .collectList();
    }

    /**
     * 拉取指定月份（yyyyMM）某赛程分类的完赛比赛球员数据表：
     * byathlete 不提供季前赛统计，季前赛按月度计分板 + 单场概要聚合。
     * 单场概要失败按空数据表返回，不阻断其余比赛
     */
    public Mono<List<EspnGameDetail>> fetchMonthBoxes(String month, int seasonType) {
        return webClientUtil.get(SCOREBOARD_URL + month + "&seasontype=" + seasonType)
                .map(EspnScoreboardParser::parseGames)
                .onErrorResume(e -> {
                    log.warn("ESPN 月度计分板拉取失败: month={}, seasonType={}, error={}",
                            month, seasonType, e.getMessage());
                    return Mono.just(List.of());
                })
                .flatMapMany(Flux::fromIterable)
                .filter(game -> game.closed() && StringUtils.isNotBlank(game.eventId()))
                .flatMap(this::fetchSummary, 8)
                .collectList();
    }

    private Mono<EspnGameDetail> fetchSummary(EspnGame game) {
        if (StringUtils.isBlank(game.eventId())) {
            return Mono.just(new EspnGameDetail(game, List.of(), List.of(), List.of()));
        }
        return webClientUtil.get(SUMMARY_URL + game.eventId())
                .map(json -> new EspnGameDetail(game, EspnScoreboardParser.parseTeamBoxes(json), EspnScoreboardParser.parseShots(json),
                        EspnScoreboardParser.parseVideos(json)))
                .onErrorResume(e -> {
                    log.warn("ESPN 比赛概要拉取失败: event={}, error={}", game.eventId(), e.getMessage());
                    return Mono.just(new EspnGameDetail(game, List.of(), List.of(), List.of()));
                });
    }

    /**
     * ESPN 球队缩写归一为库内体系（排行等 ESPN 数据源共用同一映射）
     */
    public static String toDbTeam(String espnAbbreviation) {
        return ESPN_TO_DB_TEAM.getOrDefault(espnAbbreviation, espnAbbreviation);
    }

    /**
     * 对阵匹配键（美东比赛日 + 主客队缩写，库内比赛与 ESPN 比赛两侧共用同一键）
     */
    public static String matchKey(LocalDate day, String awayTeam, String homeTeam) {
        return day.format(DATE_FORMATTER) + "|" + awayTeam + "|" + homeTeam;
    }

    /**
     * 高光视频（概要接口 videos：mp4 为 ESPN CDN 直链，webUrl 为 ESPN 视频页兜底）
     */
    public record EspnVideo(long id, String headline, String description, int duration,
                            String thumbnail, String mp4, String webUrl, String published) {
    }

    /**
     * ESPN 单场比赛（matchKey 为「美东比赛日|客队缩写|主队缩写」，缩写已归一为库内体系；
     * 未开赛比分保留 null，避免写出 0 破坏库内 NULL 语义；periods 为每节得分，无数据为空列表）
     */
    public record EspnGame(String matchKey, Integer awayScore, Integer homeScore, String status, boolean closed,
                           String eventId, List<Integer> awayPeriods, List<Integer> homePeriods,
                           String statusDetail, int period, String clock) {
    }

    /**
     * ESPN 单场比赛详情（game 为计分板条目，boxes 为双方球员数据表，shots 为投篮分布，
     * 概要拉取失败时均为空列表）
     */
    public record EspnGameDetail(EspnGame game, List<EspnTeamBox> boxes, List<EspnShot> shots,
                                  List<EspnVideo> videos) {
    }

    /**
     * 单队球员数据表（columns 为表头，players 行内 stats 与表头按位对齐）
     */
    public record EspnTeamBox(String team, List<String> columns, List<EspnPlayerLine> players) {
    }

    /**
     * 球员单场数据行（id 为 ESPN 运动员 id，played 为未 DNP；stats 为原始字符串，如 "4-8" 命中率格式）
     */
    public record EspnPlayerLine(String id, String name, String shortName, String jersey,
                                 String headshot, boolean starter, boolean played, List<String> stats) {
    }

    /**
     * 单次投篮（坐标单位英尺：x 场地宽度 0~50，y 距底线深度；made 为是否命中，value 为出手分值 2/3）
     */
    public record EspnShot(String athleteId, int period, String clock, int x, int y,
                           boolean made, int value, String shotType, String text) {
    }
}
