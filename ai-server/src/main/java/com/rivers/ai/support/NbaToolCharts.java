package com.rivers.ai.support;

import com.rivers.core.util.JsonUtils;
import org.springframework.ai.chat.model.ToolContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static com.rivers.ai.constant.NbaJsonKeys.*;

/**
 * AI 工具图表构造：把工具查询结果转为前端 chart 事件 payload。
 */
public final class NbaToolCharts {

    private static final Map<String, String> STAT_LABELS = Map.of(
            POINTS, "场均得分",
            REBOUNDS, "场均篮板",
            ASSISTS, "场均助攻",
            STEALS, "场均抢断",
            BLOCKS, "场均盖帽",
            "threePointers", "三分命中",
            "fieldGoalPercentage", "命中率");

    private NbaToolCharts() {
    }

    private static double one(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    /** 对比图表：数据来自工具查询结果，流式结束后由后端以 chart 事件下发 */
    public static void attachCompareChart(ToolContext toolContext, JsonNode seasonA, JsonNode seasonB) {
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

    static ObjectNode chartSeries(String name, JsonNode season) {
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

    static ObjectNode compactGame(JsonNode game) {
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

    static void attachChart(ToolContext context, ObjectNode chart) {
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

    static ObjectNode chartSeriesNode(String name, List<Double> values) {
        ObjectNode series = JsonUtils.newObject();
        series.put(NAME, name);
        ArrayNode data = series.putArray(DATA);
        values.forEach(data::add);
        return series;
    }

    /** 球队赛季数据：前 6 项有联盟均值的指标，对比联盟平均 */
    public static void attachTeamChart(ToolContext context, JsonNode teamNode, JsonNode data) {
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
    public static void attachPlayerSeasonChart(ToolContext context, JsonNode root) {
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
    public static void attachLeadersChart(ToolContext context, JsonNode root) {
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
    public static void attachStandingsChart(ToolContext context, JsonNode root) {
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

    private static String shortName(String name) {
        String trimmed = name == null ? "" : name.trim();
        int index = trimmed.lastIndexOf(' ');
        return index > 0 ? trimmed.substring(index + 1) : trimmed;
    }

}
