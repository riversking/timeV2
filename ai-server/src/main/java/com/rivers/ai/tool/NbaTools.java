package com.rivers.ai.tool;

import com.rivers.ai.client.MomentServerClient;
import com.rivers.ai.client.NbaServerClient;
import com.rivers.core.util.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
public class NbaTools {

    private static final Logger log = LoggerFactory.getLogger(NbaTools.class);

    private static final int MAX_RESULT_LENGTH = 4000;

    private static final Duration TIMEOUT = Duration.ofSeconds(8);

    private static final java.time.ZoneId SHANGHAI = java.time.ZoneId.of("Asia/Shanghai");

    private final NbaServerClient client;

    private final MomentServerClient momentClient;

    public NbaTools(NbaServerClient client, MomentServerClient momentClient) {
        this.client = client;
        this.momentClient = momentClient;
    }

    @Tool(description = "查询 NBA 最近的比赛列表，返回比赛日期、对阵、比分与状态")
    public String getRecentGames() {
        return call("getRecentGames", client.getRecentGames(Map.of()));
    }

    @Tool(description = "查询指定月份的 NBA 比赛日历，返回每天的比赛场次")
    public String getGameCalendar(
            @ToolParam(description = "月份，格式 yyyy-MM，例如 2026-12") String month) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("season", 0);
        body.put("teamId", 0);
        body.put("month", month);
        return call("getGameCalendar", client.getGameCalendar(body));
    }

    @Tool(description = "按比赛ID查询比赛详情，含每节比分与双方球员数据")
    public String getGameDetail(
            @ToolParam(description = "比赛ID（game.id，可从近期比赛列表获取）") long gameId) {
        return call("getGameDetail", client.getGameDetail(Map.of("gameId", gameId)));
    }

    @Tool(description = "查询指定赛季的球队排名（战绩、胜负、胜率等）")
    public String getTeamStandings(
            @ToolParam(description = "赛季年份，例如 2027；传 0 表示当前赛季") int season) {
        return call("getTeamStandings", client.getTeamStandings(Map.of("season", season)));
    }

    @Tool(description = "查询指定赛季的球员数据排行榜。statType 可选：points/rebounds/assists/steals/blocks/threePointers/fieldGoalPercentage")
    public String getPlayerStatLeaders(
            @ToolParam(description = "赛季年份，传 0 表示当前赛季") int season,
            @ToolParam(description = "统计类型，例如 points") String statType,
            @ToolParam(description = "返回条数，建议 5-10") int limit) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("season", season);
        body.put("statType", statType);
        body.put("limit", limit);
        return call("getPlayerStatLeaders", client.getPlayerStatLeaders(body));
    }

    @Tool(description = "按姓名模糊搜索球员，返回球员ID、英文姓名、球队、位置、身高体重等。"
            + "库里/詹姆斯等中文名必须先翻译成英文全名（如 Stephen Curry、LeBron James）再检索；"
            + "全名搜不到时必须改用姓氏片段（如 James）再搜一次")
    public String searchPlayers(
            @ToolParam(description = "球员英文姓名或姓氏片段，例如 LeBron James 或 James") String keyword,
            @ToolParam(description = "返回条数，建议 5-10") int limit) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("currentPage", 1);
        body.put("pageSize", Math.min(Math.max(limit, 1), 20));
        body.put("playerName", keyword);
        body.put("teamId", 0);
        return call("searchPlayers", client.searchPlayers(body));
    }

    @Tool(description = "按球员ID查询球员详情（球队、位置、身高体重、生日、大学、薪资等）")
    public String getPlayerDetail(
            @ToolParam(description = "球员ID，可从 searchPlayers 结果获取") long playerId) {
        return call("getPlayerDetail", client.getPlayerDetail(Map.of("playerId", playerId)));
    }

    @Tool(description = "查询指定球员本赛季的场均数据与联盟对比。playerId 必须来自 searchPlayers 的返回结果，禁止猜测")
    public String getPlayerSeasonStats(
            @ToolParam(description = "球员ID") long playerId) {
        return call("getPlayerSeasonStats", client.getPlayerSeasonStats(Map.of("playerId", playerId)));
    }

    @Tool(description = "查询最新 NBA 新闻列表")
    public String getNews(
            @ToolParam(description = "返回条数，建议 5-10") int limit) {
        return call("getNews", client.getNews(Map.of("limit", limit)));
    }

    @Tool(description = "按新闻ID查询新闻详情正文")
    public String getNewsDetail(
            @ToolParam(description = "新闻ID，可从新闻列表获取") String id) {
        return call("getNewsDetail", client.getNewsDetail(Map.of("id", id)));
    }


    @Tool(description = "对比两名球员最近赛季的场均数据（得分/篮板/助攻/抢断/盖帽/三分/命中率与联盟排名）。"
            + "姓名用英文（中文名先翻译），如 LeBron James 与 Stephen Curry；名字有歧义时返回候选列表")
    public String comparePlayers(
            @ToolParam(description = "球员A的英文姓名或姓氏") String playerA,
            @ToolParam(description = "球员B的英文姓名或姓氏") String playerB) {
        JsonNode refA = resolveUniquePlayer(playerA);
        if (refA == null) {
            return "{\"error\":\"未查询到球员：" + playerA + "\"}";
        }
        if (refA.has("ambiguous")) {
            return refA.toString();
        }
        JsonNode refB = resolveUniquePlayer(playerB);
        if (refB == null) {
            return "{\"error\":\"未查询到球员：" + playerB + "\"}";
        }
        if (refB.has("ambiguous")) {
            return refB.toString();
        }
        ObjectNode seasonA = playerSeasonSummary(refA);
        ObjectNode seasonB = playerSeasonSummary(refB);
        if (seasonA == null || seasonB == null) {
            return "{\"error\":\"部分球员的赛季数据暂未查询到\"}";
        }
        return limit("{\"playerA\":" + seasonA.toString() + ",\"playerB\":" + seasonB.toString() + "}");
    }

    @Tool(description = "查询某支球队本赛季的整体表现：球队场均数据及联盟排名、队内各项数据王。"
            + "球队用英文缩写或英文名（中文队名先翻译，如 湖人 → Lakers / LAL）")
    public String getTeamSeasonOverview(
            @ToolParam(description = "球队英文缩写或名称，如 LAL、Lakers") String team) {
        JsonNode teamNode = resolveTeam(team);
        if (teamNode == null) {
            return "{\"error\":\"未找到球队，请使用英文缩写或英文名，如 LAL / Lakers\"}";
        }
        int season = currentSeason();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("teamId", teamNode.path("teamId").asLong());
        body.put("season", season);
        JsonNode root = callTree("getTeamSeasonStats", client.getTeamSeasonStats(body));
        JsonNode data = root == null ? null : root.path("data");
        JsonNode lines = data == null ? null : data.path("lines");
        if (lines == null || !lines.isArray() || lines.size() == 0) {
            return "{\"error\":\"暂未查询到该球队的赛季数据\"}";
        }
        ObjectNode out = JsonUtils.newObject();
        out.put("team", JsonUtils.text(data, "team", JsonUtils.text(teamNode, "key", "")));
        out.put("teamName", JsonUtils.text(teamNode, "name", ""));
        out.put("season", data.path("season").asInt(season));
        out.put("games", data.path("games").asInt());
        ArrayNode stats = out.putArray("stats");
        for (JsonNode line : lines) {
            ObjectNode item = stats.addObject();
            item.put("label", JsonUtils.text(line, "label", ""));
            item.put("value", one(line.path("value").asDouble()));
            item.put("leagueRank", line.path("rank").asInt());
        }
        ArrayNode leaders = out.putArray("leaders");
        for (JsonNode group : data.path("leaders")) {
            ObjectNode grp = leaders.addObject();
            grp.put("label", JsonUtils.text(group, "label", ""));
            ArrayNode top = grp.putArray("top");
            int count = 0;
            for (JsonNode player : group.path("players")) {
                if (count++ >= 3) {
                    break;
                }
                ObjectNode item = top.addObject();
                item.put("name", JsonUtils.text(player, "name", ""));
                item.put("value", one(player.path("value").asDouble()));
            }
        }
        return limit(out.toString());
    }

    @Tool(description = "查询某支球队的当前阵容：球员姓名、位置、号码、身高体重、球龄与球员ID")
    public String getTeamRoster(
            @ToolParam(description = "球队英文缩写或名称，如 LAL、Lakers") String team) {
        JsonNode teamNode = resolveTeam(team);
        if (teamNode == null) {
            return teamNotFound();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("currentPage", 1);
        body.put("pageSize", 100);
        body.put("playerName", "");
        body.put("teamId", teamNode.path("teamId").asInt());
        JsonNode root = callTree("getTeamRoster", client.searchPlayers(body));
        JsonNode players = root == null ? null : root.path("data").path("players");
        if (players == null || !players.isArray() || players.size() == 0) {
            return "{\"error\":\"暂未查询到该球队阵容\"}";
        }
        ObjectNode out = teamBase(teamNode);
        ArrayNode list = out.putArray("players");
        for (JsonNode player : players) {
            ObjectNode item = list.addObject();
            item.put("playerId", player.path("playerId").asLong());
            item.put("name", JsonUtils.text(player, "draftKingsName", ""));
            item.put("position", JsonUtils.text(player, "position", ""));
            item.put("jersey", player.path("jersey").asInt());
            item.put("height", player.path("height").asInt());
            item.put("weight", player.path("weight").asInt());
            item.put("experience", player.path("experience").asInt());
        }
        out.put("count", players.size());
        return limit(out.toString());
    }

    @Tool(description = "查询某支球队的赛程：最近已结束的比赛或接下来的比赛，返回日期、主客队与比分。"
            + "direction 可选 recent（默认，最近打完）或 upcoming（未来将打）")
    public String getTeamSchedule(
            @ToolParam(description = "球队英文缩写或名称，如 LAL、Lakers") String team,
            @ToolParam(description = "recent 或 upcoming，默认 recent") String direction) {
        JsonNode teamNode = resolveTeam(team);
        if (teamNode == null) {
            return teamNotFound();
        }
        boolean upcoming = direction != null && direction.toLowerCase().contains("up");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("currentPage", 1);
        body.put("pageSize", 8);
        body.put("season", currentSeason());
        body.put("teamId", teamNode.path("teamId").asInt());
        body.put("anchorDay", LocalDate.now(SHANGHAI).toString());
        body.put("timelineMode", upcoming ? "forward" : "backward");
        JsonNode root = callTree("getTeamSchedule", client.getGamePage(body));
        JsonNode games = root == null ? null : root.path("data").path("games");
        if (games == null || !games.isArray() || games.size() == 0) {
            return "{\"error\":\"暂未查询到该球队的赛程\"}";
        }
        ObjectNode out = teamBase(teamNode);
        out.put("direction", upcoming ? "upcoming" : "recent");
        ArrayNode list = out.putArray("games");
        for (int i = games.size() - 1; i >= 0; i--) {
            JsonNode game = games.get(i);
            ObjectNode item = list.addObject();
            item.put("gameId", game.path("gameId").asLong());
            item.put("day", JsonUtils.text(game, "day", ""));
            item.put("dateTime", JsonUtils.text(game, "dateTime", ""));
            item.put("awayTeam", JsonUtils.text(game, "awayTeam", ""));
            item.put("homeTeam", JsonUtils.text(game, "homeTeam", ""));
            item.put("awayScore", game.path("awayTeamScore").asInt());
            item.put("homeScore", game.path("homeTeamScore").asInt());
            item.put("status", JsonUtils.text(game, "status", ""));
        }
        return limit(out.toString());
    }

    @Tool(description = "查询某支球队最近的交易/签约动态（ESPN 交易流水，含日期与描述）")
    public String getTeamTransactions(
            @ToolParam(description = "球队英文缩写或名称，如 LAL、Lakers") String team,
            @ToolParam(description = "返回条数，建议 5-10") int limit) {
        JsonNode teamNode = resolveTeam(team);
        if (teamNode == null) {
            return teamNotFound();
        }
        String key = JsonUtils.text(teamNode, "key", "");
        JsonNode teamsRoot = callTree("getEspnTeams", client.getEspnTeams(Map.of()));
        JsonNode espnTeams = teamsRoot == null ? null : teamsRoot.path("data").path("teams");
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
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("currentPage", 1);
        body.put("pageSize", Math.min(Math.max(limit, 1), 20));
        body.put("teamId", espnId);
        JsonNode root = callTree("getTeamTransactions", client.getEspnTransactionPage(body));
        JsonNode transactions = root == null ? null : root.path("data").path("transactions");
        if (transactions == null || !transactions.isArray() || transactions.size() == 0) {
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
        JsonNode root = callTree("getMySocial", momentClient.getMySocial(userId, Map.of()));
        JsonNode data = root == null ? null : root.path("data");
        if (data == null || !data.isObject()) {
            return "{\"error\":\"关注信息暂不可用\"}";
        }
        ObjectNode out = JsonUtils.newObject();
        ArrayNode teamList = out.putArray("teams");
        JsonNode ids = data.path("communityTeamIds");
        if (ids.isArray() && ids.size() > 0) {
            JsonNode page = callTree("getTeamPage", client.getTeamPage(Map.of("currentPage", 1, "pageSize", 50)));
            JsonNode teams = page == null ? null : page.path("data").path("teams");
            for (JsonNode id : ids) {
                if (teams == null || !teams.isArray()) {
                    break;
                }
                for (JsonNode team : teams) {
                    if (team.path("teamId").asLong() == id.asLong()) {
                        ObjectNode item = teamList.addObject();
                        item.put("teamId", team.path("teamId").asLong());
                        item.put("team", JsonUtils.text(team, "key", ""));
                        item.put("teamName", JsonUtils.text(team, "name", ""));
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
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("currentPage", 1);
        body.put("pageSize", 10);
        body.put("playerName", keyword);
        body.put("teamId", 0);
        JsonNode root = callTree("searchPlayers", client.searchPlayers(body));
        JsonNode players = root == null ? null : root.path("data").path("players");
        if (players == null || !players.isArray() || players.size() == 0) {
            return null;
        }
        JsonNode matched = null;
        for (JsonNode player : players) {
            if (keyword.equalsIgnoreCase(JsonUtils.text(player, "draftKingsName", ""))) {
                matched = player;
                break;
            }
        }
        if (matched == null && players.size() == 1) {
            matched = players.get(0);
        }
        if (matched != null) {
            ObjectNode ref = JsonUtils.newObject();
            ref.put("playerId", matched.path("playerId").asLong());
            ref.put("name", JsonUtils.text(matched, "draftKingsName", ""));
            ref.put("team", JsonUtils.text(matched, "team", ""));
            ref.put("position", JsonUtils.text(matched, "position", ""));
            return ref;
        }
        ObjectNode ambiguous = JsonUtils.newObject();
        ambiguous.put("ambiguous", true);
        ambiguous.put("message", "名字存在多名候选，请让用户确认后再查");
        ArrayNode candidates = ambiguous.putArray("candidates");
        int count = 0;
        for (JsonNode player : players) {
            if (count++ >= 5) {
                break;
            }
            ObjectNode item = candidates.addObject();
            item.put("name", JsonUtils.text(player, "draftKingsName", ""));
            item.put("team", JsonUtils.text(player, "team", ""));
            item.put("position", JsonUtils.text(player, "position", ""));
        }
        return ambiguous;
    }

    private ObjectNode teamBase(JsonNode teamNode) {
        ObjectNode out = JsonUtils.newObject();
        out.put("team", JsonUtils.text(teamNode, "key", ""));
        out.put("teamName", JsonUtils.text(teamNode, "name", ""));
        return out;
    }

    private String teamNotFound() {
        return "{\"error\":\"未找到球队，请使用英文缩写或英文名，如 LAL / Lakers\"}";
    }

    private ObjectNode playerSeasonSummary(JsonNode ref) {
        long playerId = ref.path("playerId").asLong();
        JsonNode root = callTree("getPlayerSeasonStats", client.getPlayerSeasonStats(Map.of("playerId", playerId)));
        JsonNode seasons = root == null ? null : root.path("data").path("seasons");
        if (seasons == null || !seasons.isArray() || seasons.size() == 0) {
            return null;
        }
        JsonNode season = seasons.get(0);
        ObjectNode out = JsonUtils.newObject();
        out.put("name", JsonUtils.text(ref, "name", ""));
        out.put("team", JsonUtils.text(season, "team", JsonUtils.text(ref, "team", "")));
        out.put("position", JsonUtils.text(ref, "position", ""));
        out.put("season", season.path("season").asInt());
        out.put("games", season.path("games").asInt());
        out.put("points", one(season.path("avgPoints").asDouble()));
        out.put("rebounds", one(season.path("avgRebounds").asDouble()));
        out.put("assists", one(season.path("avgAssists").asDouble()));
        out.put("steals", one(season.path("avgSteals").asDouble()));
        out.put("blocks", one(season.path("avgBlocks").asDouble()));
        out.put("threePointersMade", one(season.path("avgThreePointersMade").asDouble()));
        out.put("fieldGoalPct", one(season.path("fieldGoalPct").asDouble()));
        JsonNode compare = season.path("leagueCompare");
        if (compare.isArray()) {
            ObjectNode ranks = out.putObject("leagueRank");
            for (JsonNode item : compare) {
                String key = JsonUtils.text(item, "key", "");
                if ("points".equals(key) || "rebounds".equals(key) || "assists".equals(key)) {
                    ranks.put(key, item.path("rank").asInt());
                }
            }
        }
        return out;
    }

    private JsonNode resolveTeam(String keyword) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("currentPage", 1);
        body.put("pageSize", 50);
        JsonNode root = callTree("getTeamPage", client.getTeamPage(body));
        JsonNode teams = root == null ? null : root.path("data").path("teams");
        if (teams == null || !teams.isArray()) {
            return null;
        }
        String kw = keyword.trim().toLowerCase();
        for (JsonNode team : teams) {
            if (kw.equalsIgnoreCase(JsonUtils.text(team, "key", ""))
                    || kw.equalsIgnoreCase(JsonUtils.text(team, "name", ""))) {
                return team;
            }
        }
        for (JsonNode team : teams) {
            if (JsonUtils.text(team, "name", "").toLowerCase().contains(kw)
                    || JsonUtils.text(team, "city", "").toLowerCase().contains(kw)) {
                return team;
            }
        }
        return null;
    }

    private int currentSeason() {
        JsonNode root = callTree("getCurrentSeason", client.getCurrentSeason(Map.of()));
        int season = root == null ? 0 : root.path("data").path("currentSeason").path("season").asInt(0);
        return season > 0 ? season : LocalDate.now().getYear() + 1;
    }

    private JsonNode callTree(String name, Mono<String> mono) {
        String raw = callRaw(name, mono);
        try {
            return JsonUtils.readTree(raw);
        } catch (Exception e) {
            return null;
        }
    }

    private double one(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private String limit(String text) {
        return text.length() > MAX_RESULT_LENGTH ? text.substring(0, MAX_RESULT_LENGTH) : text;
    }

    private String call(String name, Mono<String> mono) {
        return limit(callRaw(name, mono));
    }

    /** 完整响应（不截断），供 JSON 解析使用；截断会破坏 JSON 结构 */
    private String callRaw(String name, Mono<String> mono) {
        try {
            String result = mono.timeout(TIMEOUT).toFuture().get(TIMEOUT.toMillis() + 1000, TimeUnit.MILLISECONDS);
            if (result == null) {
                return "{\"error\":\"empty result\"}";
            }
            log.info("nba tool {} length={}", name, result.length());
            return result;
        } catch (Exception e) {
            log.warn("nba tool {} failed: {}", name, e.toString());
            return "{\"error\":\"nba data unavailable\"}";
        }
    }
}