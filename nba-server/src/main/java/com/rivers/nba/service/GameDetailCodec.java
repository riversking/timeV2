package com.rivers.nba.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.rivers.nba.GameDetail;
import com.rivers.nba.GameInfo;
import com.rivers.nba.PeriodScore;
import com.rivers.nba.PlayerGameStatLine;
import com.rivers.nba.PlayerShot;
import com.rivers.nba.TeamBoxScore;
import com.rivers.nba.client.EspnScoreboardClient.EspnGame;
import com.rivers.nba.client.EspnScoreboardClient.EspnGameDetail;
import com.rivers.nba.client.EspnScoreboardClient.EspnPlayerLine;
import com.rivers.nba.client.EspnScoreboardClient.EspnShot;
import com.rivers.nba.client.EspnScoreboardClient.EspnTeamBox;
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
public final class GameDetailCodec {

    private static final String PERIODS = "periods";
    private static final String AWAY_BOX = "awayBox";
    private static final String HOME_BOX = "homeBox";
    private static final String TEAM = "team";
    private static final String COLUMNS = "columns";
    private static final String PLAYERS = "players";
    private static final String NAME = "name";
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

    private GameDetailCodec() {
    }

    /**
     * ESPN 详情转库内 JSON：每节比分缺项补 0，球员数据表按库内主客队缩写归属
     */
    public static String toJson(EspnGameDetail detail, String awayTeam, String homeTeam) {
        JSONObject root = new JSONObject();
        root.put(PERIODS, toPeriodsJson(detail.game()));
        Map<String, List<EspnShot>> shotsByAthlete = detail.shots().stream()
                .collect(Collectors.groupingBy(EspnShot::athleteId));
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
        JSONObject root = JSON.parseObject(json);
        JSONArray periods = root.getJSONArray(PERIODS);
        if (periods != null) {
            for (int i = 0; i < periods.size(); i++) {
                JSONObject period = periods.getJSONObject(i);
                builder.addPeriods(PeriodScore.newBuilder()
                        .setPeriod(period.getIntValue("period"))
                        .setAwayScore(period.getIntValue("awayScore"))
                        .setHomeScore(period.getIntValue("homeScore"))
                        .build());
            }
        }
        JSONObject awayBox = root.getJSONObject(AWAY_BOX);
        if (awayBox != null) {
            builder.setAwayBox(toBoxScore(awayBox));
        }
        JSONObject homeBox = root.getJSONObject(HOME_BOX);
        if (homeBox != null) {
            builder.setHomeBox(toBoxScore(homeBox));
        }
        return builder.build();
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

    private static JSONObject toBoxJson(EspnTeamBox box, Map<String, List<EspnShot>> shotsByAthlete) {
        JSONObject json = new JSONObject();
        json.put(TEAM, box.team());
        json.put(COLUMNS, box.columns());
        List<JSONObject> players = new ArrayList<>(box.players().size());
        for (EspnPlayerLine line : box.players()) {
            JSONObject player = new JSONObject();
            player.put(ID, line.id());
            player.put(NAME, line.name());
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