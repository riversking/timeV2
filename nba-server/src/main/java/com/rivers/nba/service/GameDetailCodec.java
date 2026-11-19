package com.rivers.nba.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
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
            JSONObject root = JSON.parseObject(json);
            return new TopPlayers(topPlayer(root.getJSONObject(AWAY_BOX)),
                    topPlayer(root.getJSONObject(HOME_BOX)));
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
            JSONArray periods = JSON.parseObject(json).getJSONArray(PERIODS);
            return periods == null ? List.of() : parsePeriods(periods);
        } catch (Exception e) {
            log.warn("解析每节比分失败: {}", e.getMessage());
            return List.of();
        }
    }

    private static List<PeriodScore> parsePeriods(JSONArray periods) {
        List<PeriodScore> result = new ArrayList<>(periods.size());
        for (int i = 0; i < periods.size(); i++) {
            JSONObject period = periods.getJSONObject(i);
            result.add(PeriodScore.newBuilder()
                    .setPeriod(period.getIntValue(PERIOD))
                    .setAwayScore(period.getIntValue("awayScore"))
                    .setHomeScore(period.getIntValue("homeScore"))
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
            JSONArray videos = JSON.parseObject(json).getJSONArray(VIDEOS);
            if (videos == null) {
                return null;
            }
            for (int i = 0; i < videos.size(); i++) {
                JSONObject video = videos.getJSONObject(i);
                if (StringUtils.isNotBlank(video.getString(THUMBNAIL))) {
                    return toHighlight(video);
                }
            }
            return null;
        } catch (Exception e) {
            log.warn("解析高光视频失败: {}", e.getMessage());
            return null;
        }
    }

    private static HighlightVideo toHighlight(JSONObject video) {
        return HighlightVideo.newBuilder()
                .setId(video.getLongValue(ID))
                .setHeadline(StringUtils.defaultString(video.getString(HEADLINE)))
                .setDescription(StringUtils.defaultString(video.getString(DESCRIPTION)))
                .setDuration(video.getIntValue(DURATION))
                .setThumbnail(StringUtils.defaultString(video.getString(THUMBNAIL)))
                .setMp4(StringUtils.defaultString(video.getString(MP4)))
                .setWebUrl(StringUtils.defaultString(video.getString(WEB_URL)))
                .setPublished(StringUtils.defaultString(video.getString(PUBLISHED)))
                .build();
    }

    private static TopPlayerInfo topPlayer(JSONObject box) {
        if (box == null) {
            return null;
        }
        JSONArray columns = box.getJSONArray(COLUMNS);
        JSONArray players = box.getJSONArray(PLAYERS);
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
        for (int i = 0; i < players.size(); i++) {
            JSONObject player = players.getJSONObject(i);
            if (Boolean.FALSE.equals(player.getBoolean(PLAYED))) {
                continue;
            }
            JSONArray stats = player.getJSONArray(STATS);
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
                        .setPlayerId(parseId(player.getString(ID)))
                        .setName(StringUtils.defaultString(player.getString(NAME)))
                        .setShortName(StringUtils.defaultString(player.getString(SHORT_NAME)))
                        .setJersey(StringUtils.defaultString(player.getString(JERSEY)))
                        .setHeadshot(StringUtils.defaultString(player.getString(HEADSHOT)))
                        .setPoints(points)
                        .setRebounds(rebounds)
                        .setAssists(assists)
                        .build();
            }
        }
        return best;
    }

    private static int columnIndex(JSONArray columns, String name) {
        for (int i = 0; i < columns.size(); i++) {
            if (name.equalsIgnoreCase(StringUtils.trimToEmpty(columns.getString(i)))) {
                return i;
            }
        }
        return -1;
    }

    private static int statValue(JSONArray stats, int index) {
        if (index < 0 || index >= stats.size()) {
            return 0;
        }
        try {
            return Integer.parseInt(StringUtils.trimToEmpty(stats.getString(index)));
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
        JSONObject root = new JSONObject();
        root.put(PERIODS, toPeriodsJson(detail.game()));
        Map<String, List<EspnShot>> shotsByAthlete = detail.shots().stream()
                .collect(Collectors.groupingBy(EspnShot::athleteId));
        root.put(VIDEOS, toVideosJson(detail.videos()));
        for (EspnTeamBox box : detail.boxes()) {
            if (box.team().equals(awayTeam)) {
                root.put(AWAY_BOX, toBoxJson(box, shotsByAthlete));
            } else if (box.team().equals(homeTeam)) {
                root.put(HOME_BOX, toBoxJson(box, shotsByAthlete));
            }
        }
        return root.toJSONString();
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
            JSONObject root = JSON.parseObject(json);
            JSONArray periods = root.getJSONArray(PERIODS);
            if (periods != null) {
                builder.addAllPeriods(parsePeriods(periods));
            }
            JSONObject awayBox = root.getJSONObject(AWAY_BOX);
            if (awayBox != null) {
                builder.setAwayBox(toBoxScore(awayBox));
            }
            JSONObject homeBox = root.getJSONObject(HOME_BOX);
            if (homeBox != null) {
                builder.setHomeBox(toBoxScore(homeBox));
            }
            JSONArray videos = root.getJSONArray(VIDEOS);
            if (videos != null) {
                for (int i = 0; i < videos.size(); i++) {
                    builder.addVideos(toHighlight(videos.getJSONObject(i)));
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
            JSONObject next = JSON.parseObject(nextJson);
            JSONObject previous = JSON.parseObject(previousJson);
            if (!next.containsKey(AWAY_BOX) && previous.containsKey(AWAY_BOX)) {
                next.put(AWAY_BOX, previous.getJSONObject(AWAY_BOX));
            }
            if (!next.containsKey(HOME_BOX) && previous.containsKey(HOME_BOX)) {
                next.put(HOME_BOX, previous.getJSONObject(HOME_BOX));
            }
            if (!next.containsKey(VIDEOS) && previous.containsKey(VIDEOS)) {
                next.put(VIDEOS, previous.getJSONArray(VIDEOS));
            }
            return next.toJSONString();
        } catch (Exception e) {
            log.warn("合并历史比赛详情失败，保留原详情: {}", e.getMessage());
            return nextJson;
        }
    }

    private static JSONArray toPeriodsJson(EspnGame game) {
        List<Integer> away = game.awayPeriods();
        List<Integer> home = game.homePeriods();
        int size = Math.max(away.size(), home.size());
        JSONArray periods = new JSONArray(size);
        for (int i = 0; i < size; i++) {
            JSONObject period = new JSONObject();
            period.put("period", i + 1);
            period.put("awayScore", i < away.size() ? away.get(i) : 0);
            period.put("homeScore", i < home.size() ? home.get(i) : 0);
            periods.add(period);
        }
        return periods;
    }

    private static JSONArray toVideosJson(List<EspnVideo> videos) {
        JSONArray array = new JSONArray(videos.size());
        for (EspnVideo video : videos) {
            JSONObject json = new JSONObject();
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

    private static JSONObject toBoxJson(EspnTeamBox box, Map<String, List<EspnShot>> shotsByAthlete) {
        JSONObject json = new JSONObject();
        json.put(TEAM, box.team());
        json.put(COLUMNS, box.columns());
        List<JSONObject> players = new ArrayList<>(box.players().size());
        for (EspnPlayerLine line : box.players()) {
            JSONObject player = new JSONObject();
            player.put(ID, line.id());
            player.put(NAME, line.name());
            player.put(SHORT_NAME, line.shortName());
            player.put(JERSEY, line.jersey());
            player.put(HEADSHOT, line.headshot());
            player.put(STARTER, line.starter());
            player.put(PLAYED, line.played());
            player.put(STATS, line.stats());
            player.put(SHOTS, toShotsJson(shotsByAthlete.getOrDefault(line.id(), List.of())));
            players.add(player);
        }
        json.put(PLAYERS, players);
        return json;
    }

    private static JSONArray toShotsJson(List<EspnShot> shots) {
        JSONArray array = new JSONArray(shots.size());
        for (EspnShot shot : shots) {
            JSONObject json = new JSONObject();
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

    private static TeamBoxScore toBoxScore(JSONObject box) {
        TeamBoxScore.Builder builder = TeamBoxScore.newBuilder()
                .setTeam(StringUtils.defaultString(box.getString(TEAM)));
        JSONArray columns = box.getJSONArray(COLUMNS);
        if (columns != null) {
            for (int i = 0; i < columns.size(); i++) {
                builder.addColumns(StringUtils.defaultString(columns.getString(i)));
            }
        }
        JSONArray players = box.getJSONArray(PLAYERS);
        if (players != null) {
            for (int i = 0; i < players.size(); i++) {
                JSONObject player = players.getJSONObject(i);
                PlayerGameStatLine.Builder line = PlayerGameStatLine.newBuilder()
                        .setAthleteId(StringUtils.defaultString(player.getString(ID)))
                        .setName(StringUtils.defaultString(player.getString(NAME)))
                        .setStarter(player.getBooleanValue(STARTER))
                        .setPlayed(player.getBooleanValue(PLAYED));
                JSONArray stats = player.getJSONArray(STATS);
                if (stats != null) {
                    for (int j = 0; j < stats.size(); j++) {
                        line.addStats(StringUtils.defaultString(stats.getString(j)));
                    }
                }
                JSONArray shots = player.getJSONArray(SHOTS);
                if (shots != null) {
                    for (int j = 0; j < shots.size(); j++) {
                        line.addShots(toPlayerShot(shots.getJSONObject(j)));
                    }
                }
                builder.addPlayers(line.build());
            }
        }
        return builder.build();
    }

    private static PlayerShot toPlayerShot(JSONObject shot) {
        return PlayerShot.newBuilder()
                .setPeriod(shot.getIntValue(PERIOD))
                .setClock(StringUtils.defaultString(shot.getString(CLOCK)))
                .setX(shot.getIntValue(X))
                .setY(shot.getIntValue(Y))
                .setMade(shot.getBooleanValue(MADE))
                .setValue(shot.getIntValue(VALUE))
                .setShotType(StringUtils.defaultString(shot.getString(TYPE)))
                .setText(StringUtils.defaultString(shot.getString(TEXT)))
                .build();
    }
}