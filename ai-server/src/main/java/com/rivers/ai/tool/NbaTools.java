package com.rivers.ai.tool;

import com.rivers.ai.client.MomentServerClient;
import com.rivers.ai.client.NbaServerClient;
import com.rivers.core.proto.ProtobufModule;
import com.rivers.core.util.JsonUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.moment.GetMySocialReq;
import com.rivers.nba.GetEspnTransactionsReq;
import com.rivers.nba.GetGameCalendarReq;
import com.rivers.nba.GetGameDetailReq;
import com.rivers.nba.GetGamesReq;
import com.rivers.nba.GetNewsDetailReq;
import com.rivers.nba.GetNewsReq;
import com.rivers.nba.GetPlayerDetailReq;
import com.rivers.nba.GetPlayerSeasonStatsReq;
import com.rivers.nba.GetPlayerStatLeadersReq;
import com.rivers.nba.GetPlayersReq;
import com.rivers.nba.GetTeamSeasonStatsReq;
import com.rivers.nba.GetTeamStandingsReq;
import com.rivers.nba.GetTeamsReq;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import static com.rivers.ai.constant.NbaJsonKeys.*;

@Component
@Slf4j
@RequiredArgsConstructor
public class NbaTools {

    private static final int MAX_RESULT_LENGTH = 4000;

    private static final Duration TIMEOUT = Duration.ofSeconds(8);

    private static final String DESC_LIMIT = "返回条数，建议 5-10";

    private static final String DESC_TEAM = "球队英文缩写或名称，如 LAL、Lakers";

    private static final java.time.ZoneId SHANGHAI = java.time.ZoneId.of("Asia/Shanghai");

    private static final Map<String, String> STAT_LABELS = Map.of(
            POINTS, "场均得分",
            REBOUNDS, "场均篮板",
            ASSISTS, "场均助攻",
            STEALS, "场均抢断",
            BLOCKS, "场均盖帽",
            "threePointers", "三分命中",
            "fieldGoalPercentage", "命中率");

    /** 把 proto 响应序列化成 JSON 文本供工具结果与解析使用（与 nba-server 返回格式一致） */
    private static final ObjectMapper PROTO_MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .addModule(new ProtobufModule())
            .build();

    private final NbaServerClient client;

    private final MomentServerClient momentClient;

    @Tool(description = "查询最近一个比赛日（今天或下一个比赛日）的全部比赛，返回对阵、比分与状态。"
            + "查询其他日期请使用 getGamesByDay")
    public String getRecentGames() {
        return call("getRecentGames", client.getRecentGames());
    }

    @Tool(description = "查询指定月份的 NBA 比赛日历，返回每天的比赛场次（日期为北京时间观赛日）")
    public String getGameCalendar(
            @ToolParam(description = "月份，格式 yyyy-MM，例如 2026-12") String month) {
        return call("getGameCalendar", client.getGameCalendar(GetGameCalendarReq.newBuilder()
                .setSeason(0).setTeamId(0).setMonth(month).build()));
    }

    @Tool(description = "按比赛ID查询比赛详情，含每节比分与双方球员数据")
    public String getGameDetail(
            @ToolParam(description = "比赛ID（game.id，可从近期比赛列表获取）") long gameId) {
        return call("getGameDetail", client.getGameDetail(GetGameDetailReq.newBuilder()
                .setGameId((int) gameId).build()));
    }

    @Tool(description = "查询指定赛季的球队排名（战绩、胜负、胜率等）")
    public String getTeamStandings(
            @ToolParam(description = "赛季年份，例如 2027；传 0 表示当前赛季") int season,
            ToolContext toolContext) {
        JsonNode root = callTree("getTeamStandings", client.getTeamStandings(
                GetTeamStandingsReq.newBuilder().setSeason(season).build()));
        attachStandingsChart(toolContext, root);
        return limit(root.toString());
    }

    @Tool(description = "查询指定赛季的球员数据排行榜。statType 可选：points/rebounds/assists/steals/blocks/threePointers/fieldGoalPercentage")
    public String getPlayerStatLeaders(
            @ToolParam(description = "赛季年份，传 0 表示当前赛季") int season,
            @ToolParam(description = "统计类型，例如 points") String statType,
            @ToolParam(description = DESC_LIMIT) int limit,
            ToolContext toolContext) {
        JsonNode root = callTree("getPlayerStatLeaders", client.getPlayerStatLeaders(
                GetPlayerStatLeadersReq.newBuilder().setSeason(season).setStatType(statType).setLimit(limit).build()));
        attachLeadersChart(toolContext, root);
        return limit(root.toString());
    }

    @Tool(description = "按姓名模糊搜索球员，返回球员ID、英文姓名、球队、位置、身高体重等。"
            + "库里/詹姆斯等中文名必须先翻译成英文全名（如 Stephen Curry、LeBron James）再检索；"
            + "全名搜不到时必须改用姓氏片段（如 James）再搜一次")
    public String searchPlayers(
            @ToolParam(description = "球员英文姓名或姓氏片段，例如 LeBron James 或 James") String keyword,
            @ToolParam(description = DESC_LIMIT) int limit) {
        return call("searchPlayers", client.getPlayerPage(GetPlayersReq.newBuilder()
                .setCurrentPage(1).setPageSize(Math.min(Math.max(limit, 1), 20))
                .setPlayerName(keyword).setTeamId(0).build()));
    }

    @Tool(description = "按球员ID查询球员详情（球队、位置、身高体重、生日、大学、薪资等）")
    public String getPlayerDetail(
            @ToolParam(description = "球员ID，可从 searchPlayers 结果获取") long playerId) {
        return call("getPlayerDetail", client.getPlayerDetail(GetPlayerDetailReq.newBuilder()
                .setPlayerId(playerId).build()));
    }

    @Tool(description = "查询指定球员本赛季的场均数据与联盟对比。playerId 必须来自 searchPlayers 的返回结果，禁止猜测")
    public String getPlayerSeasonStats(
            @ToolParam(description = "球员ID") long playerId,
            ToolContext toolContext) {
        JsonNode root = callTree("getPlayerSeasonStats", client.getPlayerSeasonStats(
                GetPlayerSeasonStatsReq.newBuilder().setPlayerId(playerId).build()));
        attachPlayerSeasonChart(toolContext, root);
        return limit(root.toString());
    }

    @Tool(description = "查询最新 NBA 新闻列表")
    public String getNews(
            @ToolParam(description = DESC_LIMIT) int limit) {
        return call("getNews", client.getNews(GetNewsReq.newBuilder().setLimit(limit).build()));
    }

    @Tool(description = "按新闻ID查询新闻详情正文")
    public String getNewsDetail(
            @ToolParam(description = "新闻ID，可从新闻列表获取") String id) {
        return call("getNewsDetail", client.getNewsDetail(GetNewsDetailReq.newBuilder().setId(id).build()));
    }


    @Tool(description = "当用户要求对比两名球员（谁更强、数据对比）时调用本工具，一次返回双方最近赛季的"
            + "场均数据与联盟排名，并自动生成对比图表；不要分别查询两人。"
            + "姓名用英文（中文名先翻译），如 LeBron James 与 Stephen Curry；名字有歧义时返回候选列表")
    public String comparePlayers(
            @ToolParam(description = "球员A的英文姓名或姓氏") String playerA,
            @ToolParam(description = "球员B的英文姓名或姓氏") String playerB,
            ToolContext toolContext) {
        log.info("comparePlayers invoked: {} vs {}", playerA, playerB);
        JsonNode refA = resolveUniquePlayer(playerA);
        if (refA == null) {
            return "{\"error\":\"未查询到球员：" + playerA + "\"}";
        }
        if (refA.has(AMBIGUOUS)) {
            return refA.toString();
        }
        JsonNode refB = resolveUniquePlayer(playerB);
        if (refB == null) {
            return "{\"error\":\"未查询到球员：" + playerB + "\"}";
        }
        if (refB.has(AMBIGUOUS)) {
            return refB.toString();
        }
        ObjectNode seasonA = playerSeasonSummary(refA);
        ObjectNode seasonB = playerSeasonSummary(refB);
        if (seasonA == null || seasonB == null) {
            return "{\"error\":\"部分球员的赛季数据暂未查询到\"}";
        }
        attachCompareChart(toolContext, seasonA, seasonB);
        return limit("{\"playerA\":" + seasonA.toString() + ",\"playerB\":" + seasonB.toString() + "}");
    }

    @Tool(description = "查询某支球队本赛季的整体表现：球队场均数据及联盟排名、队内各项数据王。"
            + "球队用英文缩写或英文名（中文队名先翻译，如 湖人 → Lakers / LAL）")
    public String getTeamSeasonOverview(
            @ToolParam(description = DESC_TEAM) String team,
            ToolContext toolContext) {
        JsonNode teamNode = resolveTeam(team);
        if (teamNode == null) {
            return "{\"error\":\"未找到球队，请使用英文缩写或英文名，如 LAL / Lakers\"}";
        }
        int season = currentSeason();
        JsonNode root = callTree("getTeamSeasonStats", client.getTeamSeasonStats(
                GetTeamSeasonStatsReq.newBuilder()
                        .setTeamId(teamNode.path(TEAM_ID).asInt()).setSeason(season).build()));
        JsonNode data = root == null ? null : root.path(DATA);
        JsonNode lines = data == null ? null : data.path("lines");
        if (lines == null || !lines.isArray() || lines.isEmpty()) {
            return "{\"error\":\"暂未查询到该球队的赛季数据\"}";
        }
        attachTeamChart(toolContext, teamNode, data);
        ObjectNode out = JsonUtils.newObject();
        out.put(TEAM, JsonUtils.text(data, TEAM, JsonUtils.text(teamNode, KEY, "")));
        out.put(TEAM_NAME, JsonUtils.text(teamNode, NAME, ""));
        out.put(SEASON, data.path(SEASON).asInt(season));
        out.put(GAMES, data.path(GAMES).asInt());
        ArrayNode stats = out.putArray("stats");
        for (JsonNode line : lines) {
            ObjectNode item = stats.addObject();
            item.put(LABEL, JsonUtils.text(line, LABEL, ""));
            item.put(VALUE, one(line.path(VALUE).asDouble()));
            item.put("leagueRank", line.path("rank").asInt());
        }
        ArrayNode leaders = out.putArray(LEADERS);
        for (JsonNode group : data.path(LEADERS)) {
            ObjectNode grp = leaders.addObject();
            grp.put(LABEL, JsonUtils.text(group, LABEL, ""));
            ArrayNode top = grp.putArray("top");
            int count = 0;
            for (JsonNode player : group.path(PLAYERS)) {
                if (count++ >= 3) {
                    break;
                }
                ObjectNode item = top.addObject();
                item.put(NAME, JsonUtils.text(player, NAME, ""));
                item.put(VALUE, one(player.path(VALUE).asDouble()));
            }
        }
        return limit(out.toString());
    }

    @Tool(description = "查询某支球队的当前阵容：球员姓名、位置、号码、身高体重、球龄与球员ID")
    public String getTeamRoster(
            @ToolParam(description = DESC_TEAM) String team) {
        JsonNode teamNode = resolveTeam(team);
        if (teamNode == null) {
            return teamNotFound();
        }
        JsonNode root = callTree("getTeamRoster", client.getPlayerPage(GetPlayersReq.newBuilder()
                .setCurrentPage(1).setPageSize(100).setPlayerName("")
                .setTeamId(teamNode.path(TEAM_ID).asInt()).build()));
        JsonNode players = root == null ? null : root.path(DATA).path(PLAYERS);
        if (players == null || !players.isArray() || players.isEmpty()) {
            return "{\"error\":\"暂未查询到该球队阵容\"}";
        }
        ObjectNode out = teamBase(teamNode);
        ArrayNode list = out.putArray(PLAYERS);
        for (JsonNode player : players) {
            ObjectNode item = list.addObject();
            item.put(PLAYER_ID, player.path(PLAYER_ID).asLong());
            item.put(NAME, JsonUtils.text(player, DRAFT_KINGS_NAME, ""));
            item.put(POSITION, JsonUtils.text(player, POSITION, ""));
            item.put("jersey", player.path("jersey").asInt());
            item.put("height", player.path("height").asInt());
            item.put("weight", player.path("weight").asInt());
            item.put("experience", player.path("experience").asInt());
        }
        out.put("count", players.size());
        return limit(out.toString());
    }

    @Tool(description = "查询某一天（北京时间观赛日）的 NBA 比赛，返回对阵、比分与状态。"
            + "用户问“今天/明天/某天”的比赛时使用；day 为北京时间日期，格式 yyyy-MM-dd")
    public String getGamesByDay(
            @ToolParam(description = "北京时间观赛日，格式 yyyy-MM-dd，如 2026-12-09") String day) {
        JsonNode root = callTree("getGamesByDay", client.getGamePage(GetGamesReq.newBuilder()
                .setCurrentPage(1).setPageSize(50).setSeason(0).setTeamId(0).setDate(day).build()));
        JsonNode games = root == null ? null : root.path(DATA).path(GAMES);
        if (games == null || !games.isArray() || games.isEmpty()) {
            return "{\"day\":\"" + day + "\",\"count\":0,\"games\":[]}";
        }
        ObjectNode out = JsonUtils.newObject();
        out.put(DAY, day);
        out.put("count", games.size());
        ArrayNode list = out.putArray(GAMES);
        for (JsonNode game : games) {
            list.add(compactGame(game));
        }
        return limit(out.toString());
    }

    @Tool(description = "查询某支球队的赛程：最近已结束的比赛或接下来的比赛，返回日期、主客队与比分。"
            + "direction 可选 recent（默认，最近打完）或 upcoming（未来将打）")
    public String getTeamSchedule(
            @ToolParam(description = DESC_TEAM) String team,
            @ToolParam(description = "recent 或 upcoming，默认 recent") String direction) {
        JsonNode teamNode = resolveTeam(team);
        if (teamNode == null) {
            return teamNotFound();
        }
        boolean upcoming = direction != null && direction.toLowerCase().contains("up");
        JsonNode root = callTree("getTeamSchedule", client.getGamePage(GetGamesReq.newBuilder()
                .setCurrentPage(1).setPageSize(8).setSeason(currentSeason())
                .setTeamId(teamNode.path(TEAM_ID).asInt())
                .setAnchorDay(LocalDate.now(SHANGHAI).toString())
                .setTimelineMode(upcoming ? "forward" : "backward").build()));
        JsonNode games = root == null ? null : root.path(DATA).path(GAMES);
        if (games == null || !games.isArray() || games.isEmpty()) {
            return "{\"error\":\"暂未查询到该球队的赛程\"}";
        }
        ObjectNode out = teamBase(teamNode);
        out.put("direction", upcoming ? "upcoming" : "recent");
        ArrayNode list = out.putArray(GAMES);
        for (int i = games.size() - 1; i >= 0; i--) {
            list.add(compactGame(games.get(i)));
        }
        return limit(out.toString());
    }

    @Tool(description = "查询某支球队最近的交易/签约动态（ESPN 交易流水，含日期与描述）")
    public String getTeamTransactions(
            @ToolParam(description = DESC_TEAM) String team,
            @ToolParam(description = DESC_LIMIT) int limit) {
        JsonNode teamNode = resolveTeam(team);
        if (teamNode == null) {
            return teamNotFound();
        }
        String key = JsonUtils.text(teamNode, KEY, "");
        JsonNode teamsRoot = callTree("getEspnTeams", client.getEspnTeams());
        JsonNode espnTeams = teamsRoot == null ? null : teamsRoot.path(DATA).path(TEAMS);
        String espnId = null;
        if (espnTeams != null && espnTeams.isArray()) {
            for (JsonNode espnTeam : espnTeams) {
                if (key.equalsIgnoreCase(JsonUtils.text(espnTeam, "abbreviation", ""))) {
                    espnId = JsonUtils.text(espnTeam, "id", "");
                    break;
                }
            }
        }
        if (espnId == null) {
            return "{\"error\":\"未找到该球队的交易数据源\"}";
        }
        JsonNode root = callTree("getTeamTransactions", client.getEspnTransactionPage(
                GetEspnTransactionsReq.newBuilder().setCurrentPage(1)
                        .setPageSize(Math.min(Math.max(limit, 1), 20)).setTeamId(espnId).build()));
        JsonNode transactions = root == null ? null : root.path(DATA).path("transactions");
        if (transactions == null || !transactions.isArray() || transactions.isEmpty()) {
            return "{\"error\":\"该球队近期暂无交易动态\"}";
        }
        ObjectNode out = teamBase(teamNode);
        ArrayNode list = out.putArray("transactions");
        for (JsonNode tx : transactions) {
            ObjectNode item = list.addObject();
            item.put("date", JsonUtils.text(tx, "date", ""));
            String description = JsonUtils.text(tx, "description", "");
            item.put("description", description.length() > 220 ? description.substring(0, 220) : description);
        }
        return limit(out.toString());
    }

    @Tool(description = "查询当前登录用户已加入的球队社区，以及关注/粉丝数量（用户问“我关注的球队/我的社区”时使用）")
    public String getMyFavorites(ToolContext toolContext) {
        String userId = toolContext == null ? null : String.valueOf(toolContext.getContext().get("userId"));
        if (userId == null || userId.isBlank() || "null".equals(userId)) {
            return "{\"error\":\"用户未登录，无法查询关注\"}";
        }
        JsonNode root = callTree("getMySocial", momentClient.getMySocial(GetMySocialReq.newBuilder()
                .setLoginUser(com.rivers.moment.LoginUser.newBuilder().setUserId(userId).setUsername(userId).build())
                .build()));
        JsonNode data = root == null ? null : root.path(DATA);
        if (data == null || !data.isObject()) {
            return "{\"error\":\"关注信息暂不可用\"}";
        }
        ObjectNode out = JsonUtils.newObject();
        ArrayNode teamList = out.putArray(TEAMS);
        JsonNode ids = data.path("communityTeamIds");
        if (ids.isArray() && !ids.isEmpty()) {
            JsonNode page = callTree("getTeamPage", client.getTeamPage(
                    GetTeamsReq.newBuilder().setCurrentPage(1).setPageSize(50).build()));
            JsonNode teams = page == null ? null : page.path(DATA).path(TEAMS);
            for (JsonNode id : ids) {
                if (teams == null || !teams.isArray()) {
                    break;
                }
                for (JsonNode team : teams) {
                    if (team.path(TEAM_ID).asLong() == id.asLong()) {
                        ObjectNode item = teamList.addObject();
                        item.put(TEAM_ID, team.path(TEAM_ID).asLong());
                        item.put(TEAM, JsonUtils.text(team, KEY, ""));
                        item.put(TEAM_NAME, JsonUtils.text(team, NAME, ""));
                        break;
                    }
                }
            }
        }
        out.put("followingCount", data.path("following").isArray() ? data.path("following").size() : 0);
        out.put("followersCount", data.path("followers").isArray() ? data.path("followers").size() : 0);
        return limit(out.toString());
    }

    /** 工具执行线程可能处于 Reactor 非阻塞线程，用 Future 等待避免 block() 守卫异常 */
    private JsonNode resolveUniquePlayer(String keyword) {
        JsonNode root = callTree("searchPlayers", client.getPlayerPage(GetPlayersReq.newBuilder()
                .setCurrentPage(1).setPageSize(10).setPlayerName(keyword).setTeamId(0).build()));
        JsonNode players = root == null ? null : root.path(DATA).path(PLAYERS);
        if (players == null || !players.isArray() || players.isEmpty()) {
            return null;
        }
        JsonNode matched = null;
        for (JsonNode player : players) {
            if (keyword.equalsIgnoreCase(JsonUtils.text(player, DRAFT_KINGS_NAME, ""))) {
                matched = player;
                break;
            }
        }
        if (matched == null && players.size() == 1) {
            matched = players.get(0);
        }
        if (matched != null) {
            ObjectNode ref = JsonUtils.newObject();
            ref.put(PLAYER_ID, matched.path(PLAYER_ID).asLong());
            ref.put(NAME, JsonUtils.text(matched, DRAFT_KINGS_NAME, ""));
            ref.put(TEAM, JsonUtils.text(matched, TEAM, ""));
            ref.put(POSITION, JsonUtils.text(matched, POSITION, ""));
            return ref;
        }
        ObjectNode ambiguous = JsonUtils.newObject();
        ambiguous.put(AMBIGUOUS, true);
        ambiguous.put("message", "名字存在多名候选，请让用户确认后再查");
        ArrayNode candidates = ambiguous.putArray("candidates");
        int count = 0;
        for (JsonNode player : players) {
            if (count++ >= 5) {
                break;
            }
            ObjectNode item = candidates.addObject();
            item.put(NAME, JsonUtils.text(player, DRAFT_KINGS_NAME, ""));
            item.put(TEAM, JsonUtils.text(player, TEAM, ""));
            item.put(POSITION, JsonUtils.text(player, POSITION, ""));
        }
        return ambiguous;
    }

    /** 对比图表：数据来自工具查询结果，流式结束后由后端以 chart 事件下发 */
    private void attachCompareChart(ToolContext toolContext, JsonNode seasonA, JsonNode seasonB) {
        if (toolContext == null || toolContext.getContext() == null || toolContext.getContext().isEmpty()) {
            return;
        }
        String nameA = JsonUtils.text(seasonA, NAME, "球员A");
        String nameB = JsonUtils.text(seasonB, NAME, "球员B");
        ObjectNode chart = JsonUtils.newObject();
        chart.put(TYPE, CHART_TYPE_BAR);
        chart.put(TITLE, nameA + " vs " + nameB);
        ArrayNode categories = chart.putArray(CATEGORIES);
        List.of("得分", "篮板", "助攻", "抢断", "盖帽", "三分").forEach(categories::add);
        ArrayNode series = chart.putArray(SERIES);
        series.add(chartSeries(nameA, seasonA));
        series.add(chartSeries(nameB, seasonB));
        attachChart(toolContext, chart);
    }

    private ObjectNode chartSeries(String name, JsonNode season) {
        ObjectNode series = JsonUtils.newObject();
        series.put(NAME, name);
        ArrayNode data = series.putArray(DATA);
        data.add(one(season.path(POINTS).asDouble()));
        data.add(one(season.path(REBOUNDS).asDouble()));
        data.add(one(season.path(ASSISTS).asDouble()));
        data.add(one(season.path(STEALS).asDouble()));
        data.add(one(season.path(BLOCKS).asDouble()));
        data.add(one(season.path("threePointersMade").asDouble()));
        return series;
    }

    private ObjectNode compactGame(JsonNode game) {
        ObjectNode item = JsonUtils.newObject();
        item.put("gameId", game.path("gameId").asLong());
        item.put(DAY, JsonUtils.text(game, DAY, ""));
        item.put("dateTime", JsonUtils.text(game, "dateTime", ""));
        item.put("awayTeam", JsonUtils.text(game, "awayTeam", ""));
        item.put("homeTeam", JsonUtils.text(game, "homeTeam", ""));
        item.put("awayScore", game.path("awayTeamScore").asInt());
        item.put("homeScore", game.path("homeTeamScore").asInt());
        item.put("status", JsonUtils.text(game, "status", ""));
        item.put("isClosed", game.path("isClosed").asBoolean(false));
        item.put("isLive", game.path("isLive").asBoolean(false));
        return item;
    }

    private void attachChart(ToolContext context, ObjectNode chart) {
        if (context == null || context.getContext() == null) {
            return;
        }
        Object sink = context.getContext().get("chartSink");
        if (sink instanceof List<?> raw) {
            @SuppressWarnings("unchecked")
            List<String> charts = (List<String>) raw;
            charts.add(chart.toString());
        }
    }

    private ObjectNode chartSeriesNode(String name, List<Double> values) {
        ObjectNode series = JsonUtils.newObject();
        series.put(NAME, name);
        ArrayNode data = series.putArray(DATA);
        values.forEach(data::add);
        return series;
    }

    /** 球队赛季数据：前 6 项有联盟均值的指标，对比联盟平均 */
    private void attachTeamChart(ToolContext context, JsonNode teamNode, JsonNode data) {
        JsonNode lines = data.path("lines");
        if (!lines.isArray()) {
            return;
        }
        List<JsonNode> picks = new ArrayList<>();
        for (JsonNode line : lines) {
            if (picks.size() >= 6) {
                break;
            }
            if (line.path(LEAGUE_AVG).asDouble() > 0) {
                picks.add(line);
            }
        }
        if (picks.size() < 2) {
            return;
        }
        ObjectNode chart = JsonUtils.newObject();
        chart.put(TYPE, CHART_TYPE_BAR);
        chart.put(TITLE, JsonUtils.text(teamNode, NAME, "球队") + " 赛季数据 vs 联盟平均");
        ArrayNode categories = chart.putArray(CATEGORIES);
        List<Double> teamValues = new ArrayList<>();
        List<Double> avgValues = new ArrayList<>();
        for (JsonNode line : picks) {
            categories.add(JsonUtils.text(line, LABEL, ""));
            teamValues.add(one(line.path(VALUE).asDouble()));
            avgValues.add(one(line.path(LEAGUE_AVG).asDouble()));
        }
        ArrayNode series = chart.putArray(SERIES);
        series.add(chartSeriesNode(JsonUtils.text(teamNode, KEY, "球队"), teamValues));
        series.add(chartSeriesNode("联盟平均", avgValues));
        attachChart(context, chart);
    }

    /** 球员赛季数据：最近赛季的联盟对比指标（本球员 vs 联盟平均） */
    private void attachPlayerSeasonChart(ToolContext context, JsonNode root) {
        JsonNode seasons = root.path(DATA).path("seasons");
        if (!seasons.isArray() || seasons.isEmpty()) {
            return;
        }
        JsonNode compare = seasons.get(0).path("leagueCompare");
        if (!compare.isArray() || compare.isEmpty()) {
            return;
        }
        ObjectNode chart = JsonUtils.newObject();
        chart.put(TYPE, CHART_TYPE_BAR);
        chart.put(TITLE, "本赛季场均数据 vs 联盟平均");
        ArrayNode categories = chart.putArray(CATEGORIES);
        List<Double> playerValues = new ArrayList<>();
        List<Double> avgValues = new ArrayList<>();
        int count = 0;
        for (JsonNode item : compare) {
            if (count++ >= 6) {
                break;
            }
            categories.add(JsonUtils.text(item, LABEL, ""));
            playerValues.add(one(item.path("playerValue").asDouble()));
            avgValues.add(one(item.path(LEAGUE_AVG).asDouble()));
        }
        ArrayNode series = chart.putArray(SERIES);
        series.add(chartSeriesNode("本球员", playerValues));
        series.add(chartSeriesNode("联盟平均", avgValues));
        attachChart(context, chart);
    }

    /** 球员数据榜：前 N 名柱状图（姓氏做标签避免拥挤） */
    private void attachLeadersChart(ToolContext context, JsonNode root) {
        JsonNode data = root.path(DATA);
        JsonNode leaders = data.path(LEADERS);
        if (!leaders.isArray() || leaders.isEmpty()) {
            return;
        }
        String statType = JsonUtils.text(data, "statType", "");
        String label = STAT_LABELS.getOrDefault(statType, "数据");
        ObjectNode chart = JsonUtils.newObject();
        chart.put(TYPE, CHART_TYPE_BAR);
        chart.put(TITLE, data.path(SEASON).asInt() + " 赛季" + label + "榜");
        ArrayNode categories = chart.putArray(CATEGORIES);
        List<Double> values = new ArrayList<>();
        int count = 0;
        for (JsonNode player : leaders) {
            if (count++ >= 8) {
                break;
            }
            categories.add(shortName(JsonUtils.text(player, NAME, "")));
            values.add(one(player.path(VALUE).asDouble()));
        }
        ArrayNode series = chart.putArray(SERIES);
        series.add(chartSeriesNode(label, values));
        attachChart(context, chart);
    }

    /** 球队排名：按胜率取前 10 的胜场柱状图 */
    private void attachStandingsChart(ToolContext context, JsonNode root) {
        JsonNode standings = root.path(DATA).path("standings");
        if (!standings.isArray() || standings.isEmpty()) {
            return;
        }
        List<JsonNode> teams = new ArrayList<>();
        standings.forEach(teams::add);
        teams.sort(Comparator.comparingDouble((JsonNode team) -> team.path("winPct").asDouble()).reversed());
        ObjectNode chart = JsonUtils.newObject();
        chart.put(TYPE, CHART_TYPE_BAR);
        chart.put(TITLE, "球队胜场 Top10");
        ArrayNode categories = chart.putArray(CATEGORIES);
        List<Double> values = new ArrayList<>();
        int count = 0;
        for (JsonNode team : teams) {
            if (count++ >= 10) {
                break;
            }
            categories.add(JsonUtils.text(team, KEY, ""));
            values.add((double) team.path("wins").asInt());
        }
        ArrayNode series = chart.putArray(SERIES);
        series.add(chartSeriesNode("胜场", values));
        attachChart(context, chart);
    }

    private String shortName(String name) {
        String trimmed = name == null ? "" : name.trim();
        int index = trimmed.lastIndexOf(' ');
        return index > 0 ? trimmed.substring(index + 1) : trimmed;
    }

    private ObjectNode teamBase(JsonNode teamNode) {
        ObjectNode out = JsonUtils.newObject();
        out.put(TEAM, JsonUtils.text(teamNode, KEY, ""));
        out.put(TEAM_NAME, JsonUtils.text(teamNode, NAME, ""));
        return out;
    }

    private String teamNotFound() {
        return "{\"error\":\"未找到球队，请使用英文缩写或英文名，如 LAL / Lakers\"}";
    }

    private ObjectNode playerSeasonSummary(JsonNode ref) {
        long playerId = ref.path(PLAYER_ID).asLong();
        JsonNode root = callTree("getPlayerSeasonStats", client.getPlayerSeasonStats(
                GetPlayerSeasonStatsReq.newBuilder().setPlayerId(playerId).build()));
        JsonNode seasons = root == null ? null : root.path(DATA).path("seasons");
        if (seasons == null || !seasons.isArray() || seasons.isEmpty()) {
            return null;
        }
        JsonNode season = seasons.get(0);
        ObjectNode out = JsonUtils.newObject();
        out.put(NAME, JsonUtils.text(ref, NAME, ""));
        out.put(TEAM, JsonUtils.text(season, TEAM, JsonUtils.text(ref, TEAM, "")));
        out.put(POSITION, JsonUtils.text(ref, POSITION, ""));
        out.put(SEASON, season.path(SEASON).asInt());
        out.put(GAMES, season.path(GAMES).asInt());
        out.put(POINTS, one(season.path("avgPoints").asDouble()));
        out.put(REBOUNDS, one(season.path("avgRebounds").asDouble()));
        out.put(ASSISTS, one(season.path("avgAssists").asDouble()));
        out.put(STEALS, one(season.path("avgSteals").asDouble()));
        out.put(BLOCKS, one(season.path("avgBlocks").asDouble()));
        out.put("threePointersMade", one(season.path("avgThreePointersMade").asDouble()));
        out.put("fieldGoalPct", one(season.path("fieldGoalPct").asDouble()));
        JsonNode compare = season.path("leagueCompare");
        if (compare.isArray()) {
            ObjectNode ranks = out.putObject("leagueRank");
            for (JsonNode item : compare) {
                String key = JsonUtils.text(item, KEY, "");
                if (POINTS.equals(key) || REBOUNDS.equals(key) || ASSISTS.equals(key)) {
                    ranks.put(key, item.path("rank").asInt());
                }
            }
        }
        return out;
    }

    private JsonNode resolveTeam(String keyword) {
        JsonNode root = callTree("getTeamPage", client.getTeamPage(
                GetTeamsReq.newBuilder().setCurrentPage(1).setPageSize(50).build()));
        JsonNode teams = root == null ? null : root.path(DATA).path(TEAMS);
        if (teams == null || !teams.isArray()) {
            return null;
        }
        String kw = keyword.trim().toLowerCase();
        for (JsonNode team : teams) {
            if (kw.equalsIgnoreCase(JsonUtils.text(team, KEY, ""))
                    || kw.equalsIgnoreCase(JsonUtils.text(team, NAME, ""))) {
                return team;
            }
        }
        for (JsonNode team : teams) {
            if (JsonUtils.text(team, NAME, "").toLowerCase().contains(kw)
                    || JsonUtils.text(team, "city", "").toLowerCase().contains(kw)) {
                return team;
            }
        }
        return null;
    }

    private int currentSeason() {
        JsonNode root = callTree("getCurrentSeason", client.getCurrentSeason());
        int season = root == null ? 0 : root.path(DATA).path("currentSeason").path(SEASON).asInt(0);
        return season > 0 ? season : LocalDate.now().getYear() + 1;
    }

    private JsonNode callTree(String name, Mono<? extends ResultVO<?>> mono) {
        return JsonUtils.readTree(callRaw(name, mono));
    }

    private double one(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private String limit(String text) {
        return text.length() > MAX_RESULT_LENGTH ? text.substring(0, MAX_RESULT_LENGTH) : text;
    }

    private String call(String name, Mono<? extends ResultVO<?>> mono) {
        return limit(callRaw(name, mono));
    }

    /** 完整响应（不截断），供 JSON 解析使用；截断会破坏 JSON 结构 */
    private String callRaw(String name, Mono<? extends ResultVO<?>> mono) {
        ResultVO<?> result = mono.timeout(TIMEOUT).block(TIMEOUT.plusSeconds(1));
        if (result == null) {
            return "{\"error\":\"empty result\"}";
        }
        String json = PROTO_MAPPER.writeValueAsString(result);
        log.info("nba tool {} length={}", name, json.length());
        return json;
    }
}