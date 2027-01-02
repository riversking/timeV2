package com.rivers.nba.support;

import com.rivers.nba.utils.IsoDateSupport;

import com.rivers.core.util.JsonUtils;
import com.rivers.nba.client.EspnScoreboardClient;
import com.rivers.nba.client.EspnScoreboardClient.EspnGame;
import com.rivers.nba.client.EspnScoreboardClient.EspnPlayerLine;
import com.rivers.nba.client.EspnScoreboardClient.EspnShot;
import com.rivers.nba.client.EspnScoreboardClient.EspnTeamBox;
import com.rivers.nba.client.EspnScoreboardClient.EspnVideo;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * ESPN 计分板/概要 JSON 解析：比赛、每节比分、投篮分布、高光视频与球员数据表。
 */
@Slf4j
public final class EspnScoreboardParser {

    private static final ZoneId GAME_ZONE = ZoneId.of("America/New_York");

    private static final Set<String> NO_SCORE_STATUSES = Set.of("Postponed", "Canceled");

    private EspnScoreboardParser() {
    }

    /**
     * 解析 ESPN 计分板比赛列表（解析失败按空列表处理）
     */
    public static List<EspnGame> parseGames(String json) {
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
    private static EspnGame parseGame(JsonNode event) {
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
        return new EspnGame(EspnScoreboardClient.matchKey(day, away.team(), home.team()),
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
                EspnScoreboardClient.toDbTeam(abbr),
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
    public static List<EspnShot> parseShots(String json) {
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
    public static List<EspnVideo> parseVideos(String json) {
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

    public static List<EspnTeamBox> parseTeamBoxes(String json) {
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
            boxes.add(new EspnTeamBox(EspnScoreboardClient.toDbTeam(abbr),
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
        return IsoDateSupport.parseOffsetDateTime(date)
                .map(parsed -> parsed.atZoneSameInstant(GAME_ZONE).toLocalDate())
                .orElseGet(() -> {
                    log.warn("ESPN 比赛日期解析失败: {}", date);
                    return null;
                });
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

}
