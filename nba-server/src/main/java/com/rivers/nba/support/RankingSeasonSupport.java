package com.rivers.nba.support;

import com.rivers.nba.model.StandingRow;
import com.rivers.nba.record.*;

import com.rivers.nba.GetTeamStandingsRes;
import com.rivers.nba.PlayerStatLeaderInfo;
import com.rivers.nba.TeamStatLeaderInfo;
import com.rivers.nba.TeamStandingInfo;
import com.rivers.nba.client.EspnRankingClient.EspnPlayerStat;
import com.rivers.nba.client.EspnRankingClient.EspnTeamStanding;
import com.rivers.nba.entity.PlayerSeasonStat;
import com.rivers.nba.entity.Team;
import com.rivers.nba.entity.TeamStanding;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.text.Normalizer;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.rivers.core.util.ValueUtils.defaultDouble;
import static com.rivers.core.util.ValueUtils.defaultInt;
import static com.rivers.core.util.ValueUtils.defaultLong;
import static com.rivers.core.util.ValueUtils.defaultString;
import static com.rivers.nba.utils.RankingMetrics.perGame;
import static com.rivers.nba.utils.RankingMetrics.shootingPercentage;

/**
 * 赛季排行榜计算与 proto 映射：球队战绩/球员统计中间行、名次、门槛过滤与响应组装。
 */
@Slf4j
public final class RankingSeasonSupport {

    private static final double QUALIFY_GAMES_RATIO = 0.25;
    private static final int MIN_QUALIFY_GAMES = 5;
    private static final int MIN_SEASON_FG_ATTEMPTS = 10;

    private static final Comparator<StandingRow> STANDING_ORDER = Comparator
            .comparingDouble((StandingRow row) -> row.winPct).reversed()
            .thenComparing(Comparator.comparingInt((StandingRow row) -> row.wins).reversed())
            .thenComparingInt(row -> row.losses)
            .thenComparing(row -> row.key);

    private RankingSeasonSupport() {
    }

    public static List<StandingRow> toStandingRows(List<EspnTeamStanding> rows, Map<String, Team> teams) {
        List<StandingRow> result = new ArrayList<>(rows.size());
        for (EspnTeamStanding row : rows) {
            Team team = teams.get(row.teamKey());
            if (team == null) {
                log.warn("ESPN 球队未匹配库内主数据: {}", row.teamKey());
                continue;
            }
            StandingRow standing = new StandingRow();
            standing.teamId = defaultInt(team.getTeamId());
            standing.key = defaultString(team.getKey());
            standing.city = defaultString(team.getCity());
            standing.name = defaultString(team.getName());
            standing.conference = defaultString(team.getConference());
            standing.division = defaultString(team.getDivision());
            standing.wins = row.wins();
            standing.losses = row.losses();
            standing.winPct = winPctOf(row.wins(), row.losses());
            standing.gamesBack = row.gamesBehind();
            standing.lastTenWins = row.lastTenWins();
            standing.lastTenLosses = row.lastTenLosses();
            standing.streakDescription = row.streak();
            standing.pointsPerGameFor = row.pointsPerGameFor();
            standing.pointsPerGameAgainst = row.pointsPerGameAgainst();
            result.add(standing);
        }
        return result;
    }

    public static List<PlayerStatRow> toPlayerStatRows(List<EspnPlayerStat> rows,
                                                        Map<String, LocalPlayer> index) {
        List<PlayerStatRow> result = new ArrayList<>(rows.size());
        for (EspnPlayerStat row : rows) {
            LocalPlayer local = resolveLocalPlayer(index, row);
            long playerId = local == null ? row.athlete().espnId() : local.playerId();
            String position = local != null && StringUtils.isNotBlank(local.position())
                    ? local.position() : row.position();
            result.add(new PlayerStatRow(playerId, row.athlete().name(), row.team(), position, row.games(),
                    row.points(), row.rebounds(), row.assists(), row.steals(), row.blocks(),
                    row.threePointersMade(), row.fieldGoalsMade(), row.fieldGoalsAttempted()));
        }
        return result;
    }

    public static LocalPlayer resolveLocalPlayer(Map<String, LocalPlayer> index, EspnPlayerStat row) {
        LocalPlayer local = index.get(normalizeName(row.athlete().name()));
        if (local != null) {
            return local;
        }
        return index.get(shortNameKey(row.athlete().firstName(), row.athlete().lastName(), row.team()));
    }

    public static GetTeamStandingsRes buildStandingsRes(StandingsData data) {
        List<StandingRow> rows = new ArrayList<>(data.rows());
        assignRanks(rows);
        // 库内/上游行序非联盟名次序，输出前按联盟+联盟名次排序（分区名次与联盟名次同序，同一比较器按子集排序）
        rows.sort(Comparator.comparing((StandingRow row) -> row.conference)
                .thenComparingInt(row -> row.conferenceRank));
        return GetTeamStandingsRes.newBuilder()
                .setSeason(data.resolvedSeason())
                .addAllStandings(rows.stream().map(RankingSeasonSupport::toStandingInfo).toList())
                .build();
    }

    public static StandingRow toStandingRow(TeamStanding entity) {
        StandingRow row = new StandingRow();
        row.teamId = defaultInt(entity.getTeamId());
        row.key = defaultString(entity.getTeamKey());
        row.city = defaultString(entity.getCity());
        row.name = defaultString(entity.getName());
        row.conference = defaultString(entity.getConference());
        row.division = defaultString(entity.getDivision());
        row.wins = defaultInt(entity.getWins());
        row.losses = defaultInt(entity.getLosses());
        row.winPct = winPctOf(row.wins, row.losses);
        row.gamesBack = defaultDouble(entity.getGamesBack());
        row.lastTenWins = defaultInt(entity.getLastTenWins());
        row.lastTenLosses = defaultInt(entity.getLastTenLosses());
        row.streakDescription = defaultString(entity.getStreakDescription());
        row.pointsPerGameFor = defaultDouble(entity.getPointsPerGameFor());
        row.pointsPerGameAgainst = defaultDouble(entity.getPointsPerGameAgainst());
        return row;
    }

    public static TeamStanding toStandingEntity(int season, StandingRow row) {
        TeamStanding entity = new TeamStanding();
        entity.setSeason(season);
        entity.setTeamId(row.teamId);
        entity.setTeamKey(row.key);
        entity.setCity(row.city);
        entity.setName(row.name);
        entity.setConference(row.conference);
        entity.setDivision(row.division);
        entity.setWins(row.wins);
        entity.setLosses(row.losses);
        entity.setGamesBack(row.gamesBack);
        entity.setLastTenWins(row.lastTenWins);
        entity.setLastTenLosses(row.lastTenLosses);
        entity.setStreakDescription(row.streakDescription);
        entity.setPointsPerGameFor(row.pointsPerGameFor);
        entity.setPointsPerGameAgainst(row.pointsPerGameAgainst);
        return entity;
    }

    /**
     * 胜率自算（避免上游对 0 场次返回异常值），保留三位小数
     */
    public static double winPctOf(int wins, int losses) {
        int games = wins + losses;
        return games > 0 ? Math.round(wins * 1000.0 / games) / 1000.0 : 0.0;
    }

    public static void assignRanks(List<StandingRow> rows) {
        assignRank(rows, row -> row.conference, (row, rank) -> row.conferenceRank = rank);
        assignRank(rows, row -> row.division, (row, rank) -> row.divisionRank = rank);
    }

    public static void assignRank(List<StandingRow> rows, Function<StandingRow, String> groupKey,
                                   BiConsumer<StandingRow, Integer> rankSetter) {
        Map<String, List<StandingRow>> grouped = rows.stream()
                .filter(row -> StringUtils.isNotBlank(groupKey.apply(row)))
                .collect(Collectors.groupingBy(groupKey));
        grouped.values().forEach(group -> {
            group.sort(STANDING_ORDER);
            for (int i = 0; i < group.size(); i++) {
                rankSetter.accept(group.get(i), i + 1);
            }
        });
    }

    public static TeamStandingInfo toStandingInfo(StandingRow row) {
        return TeamStandingInfo.newBuilder()
                .setTeamId(row.teamId)
                .setKey(row.key)
                .setCity(row.city)
                .setName(row.name)
                .setConference(row.conference)
                .setDivision(row.division)
                .setWins(row.wins)
                .setLosses(row.losses)
                .setWinPct(row.winPct)
                .setGamesBack(row.gamesBack)
                .setConferenceRank(row.conferenceRank)
                .setDivisionRank(row.divisionRank)
                .setLastTenWins(row.lastTenWins)
                .setLastTenLosses(row.lastTenLosses)
                .setStreakDescription(row.streakDescription)
                .setPointsPerGameFor(row.pointsPerGameFor)
                .setPointsPerGameAgainst(row.pointsPerGameAgainst)
                .build();
    }

    /**
     * 赛季球队榜：按球队汇总球员赛季总计，场次取队内最高出场数，场均 = 全队总计 / 场次
     */
    public static List<TeamStatLeaderInfo> rankTeamLeaders(List<PlayerStatRow> rows, String statType, int limit) {
        Map<String, TeamAggregate> aggregates = new LinkedHashMap<>();
        for (PlayerStatRow row : rows) {
            if (StringUtils.isBlank(row.team()) || row.games() <= 0) {
                continue;
            }
            TeamAggregate agg = aggregates.computeIfAbsent(row.team(), TeamAggregate::new);
            agg.games = Math.max(agg.games, row.games());
            agg.points += row.points();
            agg.rebounds += row.rebounds();
            agg.assists += row.assists();
            agg.steals += row.steals();
            agg.blockedShots += row.blockedShots();
            agg.threePointersMade += row.threePointersMade();
            agg.fieldGoalsMade += row.fieldGoalsMade();
            agg.fieldGoalsAttempted += row.fieldGoalsAttempted();
        }
        return aggregates.values().stream()
                .filter(agg -> agg.games > 0)
                .map(agg -> new TeamLeaderCandidate(agg, teamStatValue(statType, agg)))
                .sorted(Comparator.comparingDouble(TeamLeaderCandidate::value).reversed()
                        .thenComparing(candidate -> candidate.aggregate().team))
                .limit(limit)
                .map(candidate -> TeamStatLeaderInfo.newBuilder()
                        .setTeam(candidate.aggregate().team)
                        .setGames(candidate.aggregate().games)
                        .setValue(candidate.value())
                        .build())
                .toList();
    }

    public static double teamStatValue(String statType, TeamAggregate team) {
        return switch (statType) {
            case "points" -> perGame(team.points, team.games);
            case "rebounds" -> perGame(team.rebounds, team.games);
            case "assists" -> perGame(team.assists, team.games);
            case "steals" -> perGame(team.steals, team.games);
            case "blocks" -> perGame(team.blockedShots, team.games);
            case "threePointers" -> perGame(team.threePointersMade, team.games);
            case "fieldGoalPercentage" -> shootingPercentage(team.fieldGoalsMade, team.fieldGoalsAttempted);
            default -> 0;
        };
    }

    /**
     * 按统计类型对全量球员统计排序取前 limit（出场场次不足者过滤；命中率另设出手门槛；赛季初场次很少时不做场次门槛过滤）
     */
    public static List<PlayerStatLeaderInfo> rankLeaders(List<PlayerStatRow> rows, String statType, int limit) {
        if (rows.isEmpty()) {
            return List.of();
        }
        int maxGames = rows.stream().mapToInt(PlayerStatRow::games).max().orElse(0);
        int minGames = maxGames <= MIN_QUALIFY_GAMES
                ? 1
                : Math.max(MIN_QUALIFY_GAMES, (int) Math.ceil(maxGames * QUALIFY_GAMES_RATIO));
        return rows.stream()
                .filter(row -> row.games() >= minGames)
                .filter(row -> !"fieldGoalPercentage".equals(statType)
                        || row.fieldGoalsAttempted() >= MIN_SEASON_FG_ATTEMPTS)
                .map(row -> new LeaderCandidate(row, statValue(statType, row)))
                .sorted(Comparator.comparingDouble(LeaderCandidate::value).reversed())
                .limit(limit)
                .map(candidate -> PlayerStatLeaderInfo.newBuilder()
                        .setPlayerId(candidate.row().playerId())
                        .setName(candidate.row().name())
                        .setTeam(candidate.row().team())
                        .setPosition(candidate.row().position())
                        .setGames(candidate.row().games())
                        .setValue(candidate.value())
                        .build())
                .toList();
    }

    public static PlayerStatRow toPlayerStatRow(PlayerSeasonStat entity) {
        return new PlayerStatRow(
                defaultLong(entity.getPlayerId()),
                defaultString(entity.getPlayerName()),
                defaultString(entity.getTeam()),
                defaultString(entity.getPosition()),
                defaultInt(entity.getGames()),
                defaultDouble(entity.getPoints()),
                defaultDouble(entity.getRebounds()),
                defaultDouble(entity.getAssists()),
                defaultDouble(entity.getSteals()),
                defaultDouble(entity.getBlockedShots()),
                defaultDouble(entity.getThreePointersMade()),
                defaultDouble(entity.getFieldGoalsMade()),
                defaultDouble(entity.getFieldGoalsAttempted()));
    }

    public static PlayerSeasonStat toPlayerStatEntity(int season, PlayerStatRow row) {
        PlayerSeasonStat entity = new PlayerSeasonStat();
        entity.setSeason(season);
        entity.setPlayerId(row.playerId());
        entity.setPlayerName(row.name());
        entity.setTeam(row.team());
        entity.setPosition(row.position());
        entity.setGames(row.games());
        entity.setPoints(row.points());
        entity.setRebounds(row.rebounds());
        entity.setAssists(row.assists());
        entity.setSteals(row.steals());
        entity.setBlockedShots(row.blockedShots());
        entity.setThreePointersMade(row.threePointersMade());
        entity.setFieldGoalsMade(row.fieldGoalsMade());
        entity.setFieldGoalsAttempted(row.fieldGoalsAttempted());
        return entity;
    }

    /**
     * 场均/命中率取值（statType 已在入口处白名单校验）
     */
    public static double statValue(String statType, PlayerStatRow player) {
        int games = player.games();
        if (games <= 0) {
            return 0;
        }
        return switch (statType) {
            case "points" -> perGame(player.points(), games);
            case "rebounds" -> perGame(player.rebounds(), games);
            case "assists" -> perGame(player.assists(), games);
            case "steals" -> perGame(player.steals(), games);
            case "blocks" -> perGame(player.blockedShots(), games);
            case "threePointers" -> perGame(player.threePointersMade(), games);
            case "fieldGoalPercentage" -> fieldGoalPercentage(player);
            default -> 0;
        };
    }


    /**
     * 未取整的场均值：名次与上限比较用原始值，避免一位小数取整后并列
     */


    /**
     * 命中率由命中/出手自算（ESPN 的 FG% 为四舍五入值），保留一位小数
     */
    public static double fieldGoalPercentage(PlayerStatRow player) {
        return shootingPercentage(player.fieldGoalsMade(), player.fieldGoalsAttempted());
    }


    /**
     * 「姓+球队+名首字母」匹配键，仅用于全名匹配失败时的唯一兜底
     */
    public static String shortNameKey(String firstName, String lastName, String team) {
        String first = normalizeName(firstName);
        String last = normalizeName(lastName);
        if (first.isEmpty() || last.isEmpty()) {
            return "";
        }
        return last + "|" + StringUtils.trimToEmpty(team) + "|" + first.charAt(0);
    }

    /**
     * 赛季球队榜聚合：场次取队内最高出场数，各项为球员赛季总计之和
     */
    public static final class TeamAggregate {

        private final String team;

        private int games;

        private double points;

        private double rebounds;

        private double assists;

        private double steals;

        private double blockedShots;

        private double threePointersMade;

        private double fieldGoalsMade;

        private double fieldGoalsAttempted;

        private TeamAggregate(String team) {
            this.team = team;
        }
    }

    private record TeamLeaderCandidate(TeamAggregate aggregate, double value) {
    }

    private record LeaderCandidate(PlayerStatRow row, double value) {
    }


    /**
     * 姓名归一：去重音/标点/大小写与 Jr./Sr./II 等后缀（ESPN 与库内写法差异）
     */
    public static String normalizeName(String name) {
        String value = StringUtils.trimToEmpty(name);
        if (value.isEmpty()) {
            return "";
        }
        String stripped = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return stripped.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "")
                .replaceFirst("(jr|sr|ii|iii|iv)$", "");
    }
}
