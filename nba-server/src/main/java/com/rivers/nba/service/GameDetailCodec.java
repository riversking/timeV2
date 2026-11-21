package com.rivers.nba.service;

import com.rivers.core.util.JsonUtils;
import com.rivers.nba.GameDetail;
import com.rivers.nba.GameInfo;
import com.rivers.nba.HighlightVideo;
import com.rivers.nba.PeriodScore;
import com.rivers.nba.PlayerGameStatLine;
import com.rivers.nba.PlayerShot;
import com.rivers.nba.TeamBoxScore;
import com.rivers.nba.TopPlayerInfo;
import com.rivers.nba.client.EspnScoreboardClient.EspnGame;
import com.rivers.nba.client.EspnScoreboardClient.EspnGameDetail;
import com.rivers.nba.client.EspnScoreboardClient.EspnPlayerLine;
import com.rivers.nba.client.EspnScoreboardClient.EspnShot;
import com.rivers.nba.client.EspnScoreboardClient.EspnTeamBox;
import com.rivers.nba.client.EspnScoreboardClient.EspnVideo;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 比赛详情 JSON 编解码：同步任务把 ESPN 详情压成紧凑 JSON 落库，
 * 读接口从库内 JSON 还原 proto（字段名与 proto JSON 的 camelCase 保持一致）
 *
 * @author rivers
 * @since 2026-11-06
 */
@Slf4j
public final class GameDetailCodec {

    private static final String PERIODS = "periods";
    private static final String AWAY_BOX = "awayBox";
    private static final String HOME_BOX = "homeBox";
    private static final String TEAM = "team";
    private static final String COLUMNS = "columns";
    private static final String PLAYERS = "players";
    private static final String NAME = "name";
    private static final String SHORT_NAME = "shortName";
    private static final String JERSEY = "jersey";
    private static final String HEADSHOT = "headshot";
    private static final String STARTER = "starter";
    private static final String PLAYED = "played";
    private static final String STATS = "stats";
    private static final String ID = "id";
    private static final String SHOTS = "shots";
    private static final String PERIOD = "period";
    private static final String CLOCK = "clock";
    private static final String X = "x";
    private static final String Y = "y";
    private static final String MADE = "made";
    private static final String VALUE = "value";
    private static final String TYPE = "type";
    private static final String TEXT = "text";
    private static final String VIDEOS = "videos";
    private static final String HEADLINE = "headline";
    private static final String DESCRIPTION = "description";
    private static final String DURATION = "duration";
    private static final String THUMBNAIL = "thumbnail";
    private static final String MP4 = "mp4";
    private static final String WEB_URL = "webUrl";
    private static final String PUBLISHED = "published";

    private GameDetailCodec() {
    }

    public record TopPlayers(TopPlayerInfo away, TopPlayerInfo home) {
    }

    /**
     * 从详情 JSON 中提取两队表现最佳球员：优先得分，其次篮板+助攻
     */
    public static TopPlayers topPlayers(String json) {
        if (StringUtils.isBlank(json)) {
            return new TopPlayers(null, null);
        }
        try {
            JsonNode root = JsonUtils.readTree(json);
            return new TopPlayers(topPlayer(JsonUtils.child(root, AWAY_BOX)),
                    topPlayer(JsonUtils.child(root, HOME_BOX)));
        } catch (Exception e) {
            log.warn("解析最佳球员失败: {}", e.getMessage());
            return new TopPlayers(null, null);
        }
    }

    /**
     * 从详情 JSON 中取每节比分，供赛程卡片展示分节得分
     */
    public static List<PeriodScore> periods(String json) {
        if (StringUtils.isBlank(json)) {
            return List.of();
        }
        try {
            JsonNode periods = JsonUtils.array(JsonUtils.readTree(json), PERIODS);
            return periods == null ? List.of() : parsePeriods(periods);
        } catch (Exception e) {
            log.warn("解析每节比分失败: {}", e.getMessage());
            return List.of();
        }
    }

    private static List<PeriodScore> parsePeriods(JsonNode periods) {
        List<PeriodScore> result = new ArrayList<>(periods.size());
        for (JsonNode period : periods) {
            result.add(PeriodScore.newBuilder()
                    .setPeriod(JsonUtils.intValue(period, PERIOD, 0))
                    .setAwayScore(JsonUtils.intValue(period, "awayScore", 0))
                    .setHomeScore(JsonUtils.intValue(period, "homeScore", 0))
                    .build());
        }
        return result;
    }

    /**
     * 从详情 JSON 中取首条带封面的高光视频，供赛程卡片预览
     */
    public static HighlightVideo topHighlight(String json) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            JsonNode videos = JsonUtils.array(JsonUtils.readTree(json), VIDEOS);
            if (videos == null) {
                return null;
            }
            for (JsonNode video : videos) {
                if (StringUtils.isNotBlank(JsonUtils.text(video, THUMBNAIL))) {
                    return toHighlight(video);
                }
            }
            return null;
        } catch (Exception e) {
            log.warn("解析高光视频失败: {}", e.getMessage());
            return null;
        }
    }

    private static HighlightVideo toHighlight(JsonNode video) {
        return HighlightVideo.newBuilder()
                .setId(JsonUtils.longValue(video, ID, 0L))
                .setHeadline(StringUtils.defaultString(JsonUtils.text(video, HEADLINE)))
                .setDescription(StringUtils.defaultString(JsonUtils.text(video, DESCRIPTION)))
                .setDuration(JsonUtils.intValue(video, DURATION, 0))
                .setThumbnail(StringUtils.defaultString(JsonUtils.text(video, THUMBNAIL)))
                .setMp4(StringUtils.defaultString(JsonUtils.text(video, MP4)))
                .setWebUrl(StringUtils.defaultString(JsonUtils.text(video, WEB_URL)))
                .setPublished(StringUtils.defaultString(JsonUtils.text(video, PUBLISHED)))
                .build();
    }

    private static TopPlayerInfo topPlayer(JsonNode box) {
        if (box == null) {
            return null;
        }
        JsonNode columns = JsonUtils.array(box, COLUMNS);
        JsonNode players = JsonUtils.array(box, PLAYERS);
        if (columns == null || players == null) {
            return null;
        }
        int pointsIndex = columnIndex(columns, "PTS");
        if (pointsIndex < 0) {
            return null;
        }
        int reboundsIndex = columnIndex(columns, "REB");
        int assistsIndex = columnIndex(columns, "AST");
        TopPlayerInfo best = null;
        int bestScore = -1;
        for (JsonNode player : players) {
            if (Boolean.FALSE.equals(JsonUtils.booleanOrNull(player, PLAYED))) {
                continue;
            }
            JsonNode stats = JsonUtils.array(player, STATS);
            if (stats == null) {
                continue;
            }
            int points = statValue(stats, pointsIndex);
            int rebounds = statValue(stats, reboundsIndex);
            int assists = statValue(stats, assistsIndex);
            int score = points * 1000 + rebounds + assists;
            if (score > bestScore) {
                bestScore = score;
                best = TopPlayerInfo.newBuilder()
                        .setPlayerId(parseId(JsonUtils.text(player, ID)))
                        .setName(StringUtils.defaultString(JsonUtils.text(player, NAME)))
                        .setShortName(StringUtils.defaultString(JsonUtils.text(player, SHORT_NAME)))
                        .setJersey(StringUtils.defaultString(JsonUtils.text(player, JERSEY)))
                        .setHeadshot(StringUtils.defaultString(JsonUtils.text(player, HEADSHOT)))
                        .setPoints(points)
                        .setRebounds(rebounds)
                        .setAssists(assists)
                        .build();
            }
        }
        return best;
    }

    private static int columnIndex(JsonNode columns, String name) {
        for (int i = 0; i < columns.size(); i++) {
            if (name.equalsIgnoreCase(StringUtils.trimToEmpty(JsonUtils.textAt(columns, i)))) {
                return i;
            }
        }
        return -1;
    }

    private static int statValue(JsonNode stats, int index) {
        if (index < 0 || index >= stats.size()) {
            return 0;
        }
        try {
            return Integer.parseInt(StringUtils.trimToEmpty(JsonUtils.textAt(stats, index)));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static long parseId(String value) {
        try {
            return Long.parseLong(StringUtils.trimToEmpty(value));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /**
     * ESPN 详情转库内 JSON：每节比分缺项补 0，球员数据表按库内主客队缩写归属
     */
    public static String toJson(EspnGameDetail detail, String awayTeam, String homeTeam) {
        ObjectNode root = JsonUtils.newObject();
        root.set(PERIODS, toPeriodsJson(detail.game()));
        Map<String, List<EspnShot>> shotsByAthlete = detail.shots().stream()
                .collect(Collectors.groupingBy(EspnShot::athleteId));
        root.set(VIDEOS, toVideosJson(detail.videos()));
        for (EspnTeamBox box : detail.boxes()) {
            if (box.team().equals(awayTeam)) {
                root.set(AWAY_BOX, toBoxJson(box, shotsByAthlete));
            } else if (box.team().equals(homeTeam)) {
                root.set(HOME_BOX, toBoxJson(box, shotsByAthlete));
            }
        }
        return JsonUtils.toJson(root);
    }

    /**
     * 库内 JSON 还原详情：比赛基础信息取当时的 Game 行（含实时比分），缺失部分留空
     */
    public static GameDetail toProto(GameInfo gameInfo, String json) {
        GameDetail.Builder builder = GameDetail.newBuilder().setGame(gameInfo);
        if (StringUtils.isBlank(json)) {
            return builder.build();
        }
        try {
            JsonNode root = JsonUtils.readTree(json);
            JsonNode periods = JsonUtils.array(root, PERIODS);
            if (periods != null) {
                builder.addAllPeriods(parsePeriods(periods));
            }
            JsonNode awayBox = JsonUtils.child(root, AWAY_BOX);
            if (awayBox != null) {
                builder.setAwayBox(toBoxScore(awayBox));
            }
            JsonNode homeBox = JsonUtils.child(root, HOME_BOX);
            if (homeBox != null) {
                builder.setHomeBox(toBoxScore(homeBox));
            }
            JsonNode videos = JsonUtils.array(root, VIDEOS);
            if (videos != null) {
                for (JsonNode video : videos) {
                    builder.addVideos(toHighlight(video));
                }
            }
        } catch (Exception e) {
            log.error("比赛详情 JSON 解析失败: gameId={}", gameInfo.getGameId(), e);
            return GameDetail.newBuilder().setGame(gameInfo).build();
        }
        return builder.build();
    }

    /**
     * 概要接口失败时保留库内已有球员数据，只用新节比分覆盖；避免一次网络抖动清空详情
     */
    public static String preserveBoxes(String nextJson, String previousJson) {
        if (StringUtils.isBlank(nextJson) || StringUtils.isBlank(previousJson)) {
            return nextJson;
        }
        try {
            ObjectNode next = (ObjectNode) JsonUtils.readTree(nextJson);
            JsonNode previous = JsonUtils.readTree(previousJson);
            if (!next.has(AWAY_BOX) && previous.has(AWAY_BOX)) {
                next.set(AWAY_BOX, previous.get(AWAY_BOX));
            }
            if (!next.has(HOME_BOX) && previous.has(HOME_BOX)) {
                next.set(HOME_BOX, previous.get(HOME_BOX));
            }
            if (!next.has(VIDEOS) && previous.has(VIDEOS)) {
                next.set(VIDEOS, previous.get(VIDEOS));
            }
            return JsonUtils.toJson(next);
        } catch (Exception e) {
            log.warn("合并历史比赛详情失败，保留原详情: {}", e.getMessage());
            return nextJson;
        }
    }

    private static ArrayNode toPeriodsJson(EspnGame game) {
        List<Integer> away = game.awayPeriods();
        List<Integer> home = game.homePeriods();
        int size = Math.max(away.size(), home.size());
        ArrayNode periods = JsonUtils.newArray();
        for (int i = 0; i < size; i++) {
            ObjectNode period = JsonUtils.newObject();
            period.put("period", i + 1);
            period.put("awayScore", i < away.size() ? away.get(i) : 0);
            period.put("homeScore", i < home.size() ? home.get(i) : 0);
            periods.add(period);
        }
        return periods;
    }

    private static ArrayNode toVideosJson(List<EspnVideo> videos) {
        ArrayNode array = JsonUtils.newArray();
        for (EspnVideo video : videos) {
            ObjectNode json = JsonUtils.newObject();
            json.put(ID, video.id());
            json.put(HEADLINE, video.headline());
            json.put(DESCRIPTION, video.description());
            json.put(DURATION, video.duration());
            json.put(THUMBNAIL, video.thumbnail());
            json.put(MP4, video.mp4());
            json.put(WEB_URL, video.webUrl());
            json.put(PUBLISHED, video.published());
            array.add(json);
        }
        return array;
    }

    private static ObjectNode toBoxJson(EspnTeamBox box, Map<String, List<EspnShot>> shotsByAthlete) {
        ObjectNode json = JsonUtils.newObject();
        json.put(TEAM, box.team());
        json.set(COLUMNS, textArray(box.columns()));
        ArrayNode players = JsonUtils.newArray();
        for (EspnPlayerLine line : box.players()) {
            ObjectNode player = JsonUtils.newObject();
            player.put(ID, line.id());
            player.put(NAME, line.name());
            player.put(SHORT_NAME, line.shortName());
            player.put(JERSEY, line.jersey());
            player.put(HEADSHOT, line.headshot());
            player.put(STARTER, line.starter());
            player.put(PLAYED, line.played());
            player.set(STATS, textArray(line.stats()));
            player.set(SHOTS, toShotsJson(shotsByAthlete.getOrDefault(line.id(), List.of())));
            players.add(player);
        }
        json.set(PLAYERS, players);
        return json;
    }

    private static ArrayNode toShotsJson(List<EspnShot> shots) {
        ArrayNode array = JsonUtils.newArray();
        for (EspnShot shot : shots) {
            ObjectNode json = JsonUtils.newObject();
            json.put(PERIOD, shot.period());
            json.put(CLOCK, shot.clock());
            json.put(X, shot.x());
            json.put(Y, shot.y());
            json.put(MADE, shot.made());
            json.put(VALUE, shot.value());
            json.put(TYPE, shot.shotType());
            json.put(TEXT, shot.text());
            array.add(json);
        }
        return array;
    }

    private static ArrayNode textArray(List<String> values) {
        ArrayNode array = JsonUtils.newArray();
        if (values != null) {
            values.forEach(array::add);
        }
        return array;
    }

    private static TeamBoxScore toBoxScore(JsonNode box) {
        TeamBoxScore.Builder builder = TeamBoxScore.newBuilder()
                .setTeam(StringUtils.defaultString(JsonUtils.text(box, TEAM)));
        JsonNode columns = JsonUtils.array(box, COLUMNS);
        if (columns != null) {
            for (JsonNode column : columns) {
                builder.addColumns(StringUtils.defaultString(column.asString()));
            }
        }
        JsonNode players = JsonUtils.array(box, PLAYERS);
        if (players != null) {
            for (JsonNode player : players) {
                PlayerGameStatLine.Builder line = PlayerGameStatLine.newBuilder()
                        .setAthleteId(StringUtils.defaultString(JsonUtils.text(player, ID)))
                        .setName(StringUtils.defaultString(JsonUtils.text(player, NAME)))
                        .setStarter(JsonUtils.booleanValue(player, STARTER, false))
                        .setPlayed(JsonUtils.booleanValue(player, PLAYED, false));
                JsonNode stats = JsonUtils.array(player, STATS);
                if (stats != null) {
                    for (JsonNode stat : stats) {
                        line.addStats(StringUtils.defaultString(stat.asString()));
                    }
                }
                JsonNode shots = JsonUtils.array(player, SHOTS);
                if (shots != null) {
                    for (JsonNode shot : shots) {
                        line.addShots(toPlayerShot(shot));
                    }
                }
                builder.addPlayers(line.build());
            }
        }
        return builder.build();
    }

    private static PlayerShot toPlayerShot(JsonNode shot) {
        return PlayerShot.newBuilder()
                .setPeriod(JsonUtils.intValue(shot, PERIOD, 0))
                .setClock(StringUtils.defaultString(JsonUtils.text(shot, CLOCK)))
                .setX(JsonUtils.intValue(shot, X, 0))
                .setY(JsonUtils.intValue(shot, Y, 0))
                .setMade(JsonUtils.booleanValue(shot, MADE, false))
                .setValue(JsonUtils.intValue(shot, VALUE, 0))
                .setShotType(StringUtils.defaultString(JsonUtils.text(shot, TYPE)))
                .setText(StringUtils.defaultString(JsonUtils.text(shot, TEXT)))
                .build();
    }
}