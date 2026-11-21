package com.rivers.nba.client;

import com.rivers.core.client.WebClientUtil;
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
import java.time.format.DateTimeParseException;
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
                .map(this::parseGames)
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
                .map(this::parseGames)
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
                .map(json -> new EspnGameDetail(game, parseTeamBoxes(json), parseShots(json),
                        parseVideos(json)))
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
     * 解析 ESPN 计分板比赛列表（解析失败按空列表处理）
     */
    private List<EspnGame> parseGames(String json) {
        JsonNode events = JsonUtils.array(JsonUtils.readTree(json), "events");
        if (events == null) {
            return List.of();
        }
        List<EspnGame> games = new ArrayList<>(events.size());
        for (JsonNode event : events) {
            EspnGame game = parseGame(event);
            if (game != null) {
                games.add(game);
            }
        }
        return games;
    }

    /**
     * 解析单场比赛：比赛日取开赛时刻的美东日期（ESPN 的 dates 参数即按此归档，与库内 day 同为美东比赛日）；
     * 缺少主客队或比赛日的异常条目跳过
     */
    private EspnGame parseGame(JsonNode event) {
        String date = StringUtils.trimToEmpty(JsonUtils.text(event, "date"));
        JsonNode competition = firstCompetition(event);
        if (competition == null || date.isEmpty()) {
            return null;
        }
        Map<String, EspnCompetitor> competitors = parseCompetitors(competition);
        EspnCompetitor away = competitors.get("away");
        EspnCompetitor home = competitors.get("home");
        LocalDate day = parseDay(date);
        if (away == null || home == null || day == null) {
            return null;
        }
        EspnGameStatus status = parseStatus(event);
        // ESPN 对未开赛比赛返回 "0" 比分，须保留 NULL 语义（写出 0 会被页面显示为 0:0）
        boolean scoreAvailable = ("in".equals(status.state()) || "post".equals(status.state()))
                && !NO_SCORE_STATUSES.contains(status.description());
        return new EspnGame(matchKey(day, away.team(), home.team()),
                scoreWhenAvailable(away.score(), scoreAvailable),
                scoreWhenAvailable(home.score(), scoreAvailable),
                mapStatus(status.state(), status.description()),
                status.completed(),
                StringUtils.trimToEmpty(JsonUtils.text(event, "id")),
                away.periods(),
                home.periods(),
                status.detail(),
                status.period(),
                status.clock());
    }

    private static JsonNode firstCompetition(JsonNode event) {
        JsonNode competitions = JsonUtils.array(event, "competitions");
        if (competitions == null || competitions.isEmpty()) {
            return null;
        }
        return competitions.get(0);
    }

    private static Map<String, EspnCompetitor> parseCompetitors(JsonNode competition) {
        JsonNode competitors = JsonUtils.array(competition, "competitors");
        if (competitors == null) {
            return Map.of();
        }
        Map<String, EspnCompetitor> result = new HashMap<>();
        for (JsonNode competitor : competitors) {
            EspnCompetitor parsed = parseCompetitor(competitor);
            if (parsed != null) {
                result.put(parsed.side(), parsed);
            }
        }
        return result;
    }

    private static EspnCompetitor parseCompetitor(JsonNode competitor) {
        String side = StringUtils.trimToEmpty(JsonUtils.text(competitor, "homeAway"));
        if (!"away".equals(side) && !"home".equals(side)) {
            return null;
        }
        String abbr = StringUtils.defaultString(
                JsonUtils.text(JsonUtils.child(competitor, "team"), "abbreviation"));
        if (StringUtils.isBlank(abbr)) {
            return null;
        }
        return new EspnCompetitor(side,
                toDbTeam(abbr),
                JsonUtils.text(competitor, "score"),
                parsePeriods(competitor));
    }

    private static EspnGameStatus parseStatus(JsonNode event) {
        JsonNode statusNode = JsonUtils.child(event, "status");
        JsonNode type = JsonUtils.child(statusNode, "type");
        if (type == null) {
            return new EspnGameStatus("", "", false, "", 0, "");
        }
        String detail = StringUtils.trimToEmpty(JsonUtils.text(type, "shortDetail"));
        if (detail.isEmpty()) {
            detail = StringUtils.trimToEmpty(JsonUtils.text(type, "detail"));
        }
        return new EspnGameStatus(
                StringUtils.trimToEmpty(JsonUtils.text(type, "state")),
                StringUtils.trimToEmpty(JsonUtils.text(type, "description")),
                JsonUtils.booleanValue(type, "completed", false),
                detail,
                JsonUtils.intValue(statusNode, "period", 0),
                StringUtils.trimToEmpty(JsonUtils.text(statusNode, "displayClock")));
    }

    private static Integer scoreWhenAvailable(String score, boolean scoreAvailable) {
        if (!scoreAvailable) {
            return null;
        }
        return parseScore(score);
    }

    /**
     * 解析单队每节比分：按 linescores 的 period 序号定位（加时赛 period 递增），
     * 缺项补 0；未开赛等无 linescores 的情况返回空列表
     */
    private static List<Integer> parsePeriods(JsonNode competitor) {
        JsonNode linescores = JsonUtils.array(competitor, "linescores");
        if (linescores == null || linescores.isEmpty()) {
            return List.of();
        }
        int maxPeriod = 0;
        for (JsonNode line : linescores) {
            maxPeriod = Math.max(maxPeriod, JsonUtils.intValue(line, "period", 0));
        }
        if (maxPeriod == 0) {
            return List.of();
        }
        List<Integer> periods = new ArrayList<>(Collections.nCopies(maxPeriod, 0));
        for (JsonNode line : linescores) {
            int period = JsonUtils.intValue(line, "period", 0);
            Double value = JsonUtils.doubleOrNull(line, "value");
            if (period >= 1 && period <= maxPeriod && value != null) {
                periods.set(period - 1, (int) Math.round(value));
            }
        }
        return periods;
    }

    /**
     * 解析概要接口的球员技术统计（boxscore.players 每队一项：表头 labels + 球员行 stats 按位对齐；
     * 队名缩写归一为库内体系；解析失败按空列表处理）
     */
    /**
     * 解析投篮点（plays 中 shootingPlay 为 true 且带有效坐标的回合；罚球无坐标不纳入分布）。
     * 坐标单位英尺：x 为场地宽度（0~50），y 为距底线深度，篮筐位于 (25, 5.25)；
     * 出手球员取 participants 第一个运动员
     */
    private static List<EspnShot> parseShots(String json) {
        JsonNode plays = JsonUtils.array(JsonUtils.readTree(json), "plays");
        if (plays == null) {
            return List.of();
        }
        List<EspnShot> shots = new ArrayList<>();
        for (JsonNode play : plays) {
            if (!JsonUtils.booleanValue(play, "shootingPlay", false)
                    || JsonUtils.intValue(play, "pointsAttempted", 0) == 1) {
                continue;
            }
            JsonNode coordinate = JsonUtils.child(play, "coordinate");
            if (coordinate == null) {
                continue;
            }
            int x = JsonUtils.intValue(coordinate, "x", 0);
            int y = JsonUtils.intValue(coordinate, "y", 0);
            // 无坐标回合用 Integer.MIN_VALUE 附近的哨兵值占位
            if (x <= -1000 || y <= -1000) {
                continue;
            }
            JsonNode participants = JsonUtils.array(play, "participants");
            String athleteId = "";
            if (participants != null && !participants.isEmpty()) {
                athleteId = StringUtils.defaultString(
                        JsonUtils.text(JsonUtils.child(participants.get(0), "athlete"), "id"));
            }
            if (StringUtils.isBlank(athleteId)) {
                continue;
            }
            JsonNode type = JsonUtils.child(play, "type");
            shots.add(new EspnShot(athleteId,
                    JsonUtils.intValue(JsonUtils.child(play, "period"), "number", 0),
                    StringUtils.defaultString(
                            JsonUtils.text(JsonUtils.child(play, "clock"), "displayValue")),
                    x,
                    y,
                    JsonUtils.booleanValue(play, "scoringPlay", false),
                    // 投篮分值为出手分值（2/3）；miss 的 scoreValue 恒为 0，不能用它区分两分/三分
                    JsonUtils.intValue(play, "pointsAttempted", 0),
                    type == null ? "" : StringUtils.trimToEmpty(JsonUtils.text(type, "text")),
                    StringUtils.trimToEmpty(JsonUtils.text(play, "text"))));
        }
        return shots;
    }

    /**
     * 解析概要接口高光视频：仅保留可直链播放的 MP4，最多 8 条
     */
    private static List<EspnVideo> parseVideos(String json) {
        JsonNode videos = JsonUtils.array(JsonUtils.readTree(json), "videos");
        if (videos == null) {
            return List.of();
        }
        List<EspnVideo> result = new ArrayList<>(videos.size());
        for (JsonNode video : videos) {
            if (result.size() >= 8) {
                break;
            }
            JsonNode links = JsonUtils.child(video, "links");
            JsonNode source = JsonUtils.child(links, "source");
            String mp4 = source == null ? ""
                    : StringUtils.trimToEmpty(JsonUtils.text(source, "href"));
            if (mp4.isEmpty()) {
                continue;
            }
            String webUrl = StringUtils.defaultString(
                    JsonUtils.text(JsonUtils.child(links, "web"), "href"));
            result.add(new EspnVideo(
                    JsonUtils.longValue(video, "id", 0L),
                    StringUtils.trimToEmpty(JsonUtils.text(video, "headline")),
                    StringUtils.trimToEmpty(JsonUtils.text(video, "description")),
                    JsonUtils.intValue(video, "duration", 0),
                    StringUtils.trimToEmpty(JsonUtils.text(video, "thumbnail")),
                    mp4,
                    webUrl,
                    StringUtils.trimToEmpty(JsonUtils.text(video, "originalPublishDate"))));
        }
        return result;
    }

    private static List<EspnTeamBox> parseTeamBoxes(String json) {
        JsonNode players = JsonUtils.array(
                JsonUtils.child(JsonUtils.readTree(json), "boxscore"), "players");
        if (players == null) {
            return List.of();
        }
        List<EspnTeamBox> boxes = new ArrayList<>(players.size());
        for (JsonNode block : players) {
            String abbr = JsonUtils.text(JsonUtils.child(block, "team"), "abbreviation");
            JsonNode statisticsList = JsonUtils.array(block, "statistics");
            JsonNode statistics = statisticsList == null || statisticsList.isEmpty()
                    ? null : statisticsList.get(0);
            if (StringUtils.isBlank(abbr) || statistics == null) {
                continue;
            }
            boxes.add(new EspnTeamBox(toDbTeam(abbr),
                    parseColumns(statistics), parsePlayerLines(statistics)));
        }
        return boxes;
    }

    private static List<String> parseColumns(JsonNode statistics) {
        JsonNode labels = JsonUtils.array(statistics, "labels");
        if (labels == null || labels.isEmpty()) {
            labels = JsonUtils.array(statistics, "names");
        }
        if (labels == null) {
            return List.of();
        }
        List<String> columns = new ArrayList<>(labels.size());
        for (JsonNode label : labels) {
            columns.add(StringUtils.trimToEmpty(label.asString()));
        }
        return columns;
    }

    private static List<EspnPlayerLine> parsePlayerLines(JsonNode statistics) {
        JsonNode athletes = JsonUtils.array(statistics, "athletes");
        if (athletes == null) {
            return List.of();
        }
        List<EspnPlayerLine> lines = new ArrayList<>(athletes.size());
        for (JsonNode athlete : athletes) {
            JsonNode athleteJson = JsonUtils.child(athlete, "athlete");
            String name = JsonUtils.text(athleteJson, "displayName");
            if (StringUtils.isBlank(name)) {
                continue;
            }
            List<String> stats = new ArrayList<>();
            JsonNode values = JsonUtils.array(athlete, "stats");
            if (values != null) {
                for (JsonNode value : values) {
                    stats.add(StringUtils.trimToEmpty(value.asString()));
                }
            }
            lines.add(new EspnPlayerLine(
                    StringUtils.defaultString(JsonUtils.text(athleteJson, "id")),
                    name,
                    StringUtils.defaultString(JsonUtils.text(athleteJson, "shortName")),
                    StringUtils.defaultString(JsonUtils.text(athleteJson, "jersey")),
                    StringUtils.defaultString(
                            JsonUtils.text(JsonUtils.child(athleteJson, "headshot"), "href")),
                    JsonUtils.booleanValue(athlete, "starter", false),
                    !JsonUtils.booleanValue(athlete, "didNotPlay", false),
                    stats));
        }
        return lines;
    }

    /**
     * ESPN 日期为 ISO UTC（秒可省略，如 2026-10-14T23:30Z，Instant.parse 不兼容无秒格式），
     * 转美东日期后作为比赛日
     */
    private static LocalDate parseDay(String date) {
        try {
            return OffsetDateTime.parse(date).atZoneSameInstant(GAME_ZONE).toLocalDate();
        } catch (DateTimeParseException e) {
            log.warn("ESPN 比赛日期解析失败: {}", date);
            return null;
        }
    }

    private static Integer parseScore(String score) {
        if (!StringUtils.isNumeric(score)) {
            return null;
        }
        return Integer.valueOf(score);
    }

    /**
     * ESPN 状态映射为库内状态词（与 SportsData 词表对齐：Scheduled/InProgress/Final/F/OT），
     * 非常规状态（Postponed/Canceled/Delayed 等）直译为描述文本
     */
    private static String mapStatus(String state, String description) {
        if ("in".equals(state)) {
            return "InProgress";
        }
        if ("post".equals(state)) {
            if (description.startsWith("Final/")) {
                return "F/" + description.substring("Final/".length());
            }
            return description.isEmpty() ? "Final" : description;
        }
        if (description.isEmpty() || "Scheduled".equals(description)) {
            return "Scheduled";
        }
        return description;
    }

    /**
     * ESPN 单侧参赛队（side 为 away/home，team 已归一为库内缩写）
     */
    private record EspnCompetitor(String side, String team, String score, List<Integer> periods) {
    }

    /**
     * ESPN 比赛状态（字段缺失时为空串，completed 缺失时为 false）
     */
    private record EspnGameStatus(String state, String description, boolean completed,
                                  String detail, int period, String clock) {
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
