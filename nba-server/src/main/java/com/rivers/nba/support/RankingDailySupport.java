package com.rivers.nba.support;

import com.rivers.nba.utils.IsoDateSupport;

import com.rivers.nba.record.*;

import com.rivers.nba.DailyLeaderInfo;
import com.rivers.nba.DailyTeamLeaderInfo;
import com.rivers.nba.GetDailyLeadersRes;
import com.rivers.nba.client.EspnScoreboardClient.EspnGame;
import com.rivers.nba.client.EspnScoreboardClient.EspnGameDetail;
import com.rivers.nba.client.EspnScoreboardClient.EspnPlayerLine;
import com.rivers.nba.client.EspnScoreboardClient.EspnTeamBox;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.rivers.core.util.ValueUtils.defaultString;
import static com.rivers.nba.utils.RankingMetrics.shootingPercentage;

/**
 * 每日最佳榜单聚合：概要数据表转行、单日统计取值与 proto 出参组装。
 */
@Slf4j
public final class RankingDailySupport {

    private static final int TEAM_LEADER_LIMIT = 5;
    private static final int MIN_DAILY_FG_ATTEMPTS = 5;

    private RankingDailySupport() {
    }

    /**
     * 概要数据表转每日最佳行：同名同队合并（同一球员当日只应有一场），并按库内球员补齐 ID/位置/头像
     */
    public static List<DailyRow> toDailyRows(List<EspnGameDetail> details, Map<String, LocalPlayer> index) {
        Map<String, DailyRow> merged = new LinkedHashMap<>();
        for (EspnGameDetail detail : details) {
            for (EspnTeamBox box : detail.boxes()) {
                Map<String, Integer> columns = columnIndex(box.columns());
                for (EspnPlayerLine line : box.players()) {
                    if (!line.played()) {
                        continue;
                    }
                    String team = StringUtils.trimToEmpty(box.team());
                    String key = team + "|" + RankingSeasonSupport.normalizeName(line.name());
                    DailyRow row = merged.computeIfAbsent(key,
                            k -> newDailyRow(line.name(), team, index.get(RankingSeasonSupport.normalizeName(line.name()))));
                    row.points += dailyStat(line, columns, "PTS");
                    row.rebounds += dailyStat(line, columns, "REB");
                    row.assists += dailyStat(line, columns, "AST");
                    row.steals += dailyStat(line, columns, "STL");
                    row.blocks += dailyStat(line, columns, "BLK");
                    addShooting(row, line, columns);
                }
            }
        }
        return new ArrayList<>(merged.values());
    }

    public static DailyRow newDailyRow(String name, String team, LocalPlayer local) {
        return new DailyRow(new DailyPlayerIdentity(name, team,
                local == null ? 0L : local.playerId(),
                local == null ? "" : defaultString(local.position()),
                local == null ? "" : defaultString(local.photoUrl())));
    }

    /**
     * 概要数据表转每日最佳球队行：单场全队球员数据合计（排序在出参时按统计类型计算）
     */
    public static List<TeamDailyRow> toDailyTeams(List<EspnGameDetail> details) {
        Map<String, TeamDailyRow> merged = new LinkedHashMap<>();
        for (EspnGameDetail detail : details) {
            String[] match = detail.game().matchKey().split("\\|");
            String away = match.length > 1 ? match[1] : "";
            String home = match.length > 2 ? match[2] : "";
            for (EspnTeamBox box : detail.boxes()) {
                String team = StringUtils.trimToEmpty(box.team());
                if (team.isEmpty()) {
                    continue;
                }
                Map<String, Integer> columns = columnIndex(box.columns());
                TeamDailyRow row = merged.computeIfAbsent(team, TeamDailyRow::new);
                for (EspnPlayerLine line : box.players()) {
                    if (!line.played()) {
                        continue;
                    }
                    row.points += dailyStat(line, columns, "PTS");
                    row.rebounds += dailyStat(line, columns, "REB");
                    row.assists += dailyStat(line, columns, "AST");
                    row.steals += dailyStat(line, columns, "STL");
                    row.blocks += dailyStat(line, columns, "BLK");
                    addTeamShooting(row, line, columns);
                }
                row.margin += teamMargin(detail.game(), team, away, home);
            }
        }
        return new ArrayList<>(merged.values());
    }

    public static void addShooting(DailyRow row, EspnPlayerLine line, Map<String, Integer> columns) {
        row.threePointers += madeCount(dailyRawStat(line, columns, "3PT"));
        String fieldGoals = dailyRawStat(line, columns, "FG");
        row.fieldGoalsMade += madeCount(fieldGoals);
        row.fieldGoalsAttempted += attemptedCount(fieldGoals);
    }

    public static void addTeamShooting(TeamDailyRow row, EspnPlayerLine line, Map<String, Integer> columns) {
        row.threePointers += madeCount(dailyRawStat(line, columns, "3PT"));
        String fieldGoals = dailyRawStat(line, columns, "FG");
        row.fieldGoalsMade += madeCount(fieldGoals);
        row.fieldGoalsAttempted += attemptedCount(fieldGoals);
    }

    /**
     * 拆分「命中-出手」格式的统计值（如 FG 的 8-17），命中数用于三分/命中率统计
     */
    public static int madeCount(String raw) {
        int dash = raw.indexOf('-');
        String made = StringUtils.trimToEmpty(dash >= 0 ? raw.substring(0, dash) : raw);
        return StringUtils.isNumeric(made) ? Integer.parseInt(made) : 0;
    }

    public static int attemptedCount(String raw) {
        int dash = raw.indexOf('-');
        String attempted = StringUtils.trimToEmpty(dash >= 0 ? raw.substring(dash + 1) : "");
        return StringUtils.isNumeric(attempted) ? Integer.parseInt(attempted) : 0;
    }

    public static int teamMargin(EspnGame game, String team, String away, String home) {
        if (game.awayScore() == null || game.homeScore() == null) {
            return 0;
        }
        if (team.equals(home)) {
            return game.homeScore() - game.awayScore();
        }
        if (team.equals(away)) {
            return game.awayScore() - game.homeScore();
        }
        return 0;
    }

    public static Map<String, Integer> columnIndex(List<String> columns) {
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < columns.size(); i++) {
            index.putIfAbsent(StringUtils.trimToEmpty(columns.get(i)).toUpperCase(Locale.ROOT), i);
        }
        return index;
    }

    public static int dailyStat(EspnPlayerLine line, Map<String, Integer> columns, String label) {
        Integer index = columns.get(label);
        if (index == null || index < 0 || index >= line.stats().size()) {
            return 0;
        }
        String raw = StringUtils.trimToEmpty(line.stats().get(index));
        return StringUtils.isNumeric(raw) ? Integer.parseInt(raw) : 0;
    }

    public static String dailyRawStat(EspnPlayerLine line, Map<String, Integer> columns, String label) {
        Integer index = columns.get(label);
        if (index == null || index < 0 || index >= line.stats().size()) {
            return "";
        }
        return StringUtils.trimToEmpty(line.stats().get(index));
    }

    public static LocalDate parseDay(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        return IsoDateSupport.parseLocalDate(value).orElseGet(() -> {
            log.warn("每日最佳日期格式非法: {}", value);
            return null;
        });
    }

    public record DailyResInput(String date, List<DailyRow> rows, List<TeamDailyRow> teams,
                                 String statType, int limit) {
    }

    public static GetDailyLeadersRes buildDailyRes(DailyResInput input) {
        String statType = input.statType();
        List<DailyRow> playerOrder = input.rows().stream()
                .filter(row -> !"fieldGoalPercentage".equals(statType)
                        || row.fieldGoalsAttempted >= MIN_DAILY_FG_ATTEMPTS)
                .sorted(Comparator.comparingDouble((DailyRow row) -> dailyStatValue(statType, row)).reversed()
                        .thenComparing(row -> row.name))
                .toList();
        List<TeamDailyRow> teamOrder = input.teams().stream()
                .filter(row -> !"fieldGoalPercentage".equals(statType)
                        || row.fieldGoalsAttempted >= MIN_DAILY_FG_ATTEMPTS)
                .sorted(Comparator.comparingDouble((TeamDailyRow row) -> dailyTeamStatValue(statType, row)).reversed()
                        .thenComparing(row -> row.team))
                .toList();
        return GetDailyLeadersRes.newBuilder()
                .setDate(input.date())
                .addAllLeaders(playerOrder.stream()
                        .limit(input.limit())
                        .map(row -> DailyLeaderInfo.newBuilder()
                                .setPlayerId(row.playerId)
                                .setName(row.name)
                                .setTeam(row.team)
                                .setPosition(row.position)
                                .setPoints(row.points)
                                .setRebounds(row.rebounds)
                                .setAssists(row.assists)
                                .setSteals(row.steals)
                                .setBlocks(row.blocks)
                                .setThreePointers(row.threePointers)
                                .setFieldGoalPercentage(shootingPercentage(row.fieldGoalsMade,
                                        row.fieldGoalsAttempted))
                                .setPhotoUrl(row.photoUrl)
                                .build())
                        .toList())
                .addAllTeams(teamOrder.stream()
                        .limit(TEAM_LEADER_LIMIT)
                        .map(row -> DailyTeamLeaderInfo.newBuilder()
                                .setTeam(row.team)
                                .setPoints(row.points)
                                .setRebounds(row.rebounds)
                                .setAssists(row.assists)
                                .setSteals(row.steals)
                                .setBlocks(row.blocks)
                                .setThreePointers(row.threePointers)
                                .setFieldGoalPercentage(shootingPercentage(row.fieldGoalsMade,
                                        row.fieldGoalsAttempted))
                                .setMargin(row.margin)
                                .build())
                        .toList())
                .build();
    }

    /**
     * 单日球员数据取值：命中率由当日命中/出手自算，其余为单场累计值
     */
    public static double dailyStatValue(String statType, DailyRow row) {
        return switch (statType) {
            case "rebounds" -> row.rebounds;
            case "assists" -> row.assists;
            case "steals" -> row.steals;
            case "blocks" -> row.blocks;
            case "threePointers" -> row.threePointers;
            case "fieldGoalPercentage" -> shootingPercentage(row.fieldGoalsMade, row.fieldGoalsAttempted);
            default -> row.points;
        };
    }

    /**
     * 单日球队数据取值：全队合计（命中率同样按合计命中/出手自算）
     */
    public static double dailyTeamStatValue(String statType, TeamDailyRow row) {
        return switch (statType) {
            case "rebounds" -> row.rebounds;
            case "assists" -> row.assists;
            case "steals" -> row.steals;
            case "blocks" -> row.blocks;
            case "threePointers" -> row.threePointers;
            case "fieldGoalPercentage" -> shootingPercentage(row.fieldGoalsMade, row.fieldGoalsAttempted);
            default -> row.points;
        };
    }


    /**
     * 每日最佳可变聚合行：球员身份与库内映射固定，单场数据累加
     */
    private record DailyPlayerIdentity(String name, String team, long playerId,
                                       String position, String photoUrl) {
    }

    public static final class DailyRow {

        private final String name;

        private final String team;

        private final long playerId;

        private final String position;

        private final String photoUrl;

        private int points;

        private int rebounds;

        private int assists;

        private int steals;

        private int blocks;

        private int threePointers;

        private int fieldGoalsMade;

        private int fieldGoalsAttempted;

        private DailyRow(DailyPlayerIdentity identity) {
            this.name = identity.name();
            this.team = identity.team();
            this.playerId = identity.playerId();
            this.position = identity.position();
            this.photoUrl = identity.photoUrl();
        }
    }

    public record DayBoxes(LocalDate day, List<EspnGameDetail> boxes) {
    }

    /**
     * 每日最佳球队可变聚合行：当日全队数据累加，margin 为净胜分
     */
    public static final class TeamDailyRow {

        private final String team;

        private int points;

        private int rebounds;

        private int assists;

        private int steals;

        private int blocks;

        private int threePointers;

        private int fieldGoalsMade;

        private int fieldGoalsAttempted;

        private int margin;

        private TeamDailyRow(String team) {
            this.team = team;
        }
    }
}
