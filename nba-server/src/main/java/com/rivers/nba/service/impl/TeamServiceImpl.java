package com.rivers.nba.service.impl;

import com.rivers.core.util.JsonUtils;
import com.rivers.core.client.WebClientUtil;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.nba.GetTeamDetailReq;
import com.rivers.nba.GetTeamDetailRes;
import com.rivers.nba.GetTeamSeasonStatsReq;
import com.rivers.nba.GetTeamSeasonStatsRes;
import com.rivers.nba.GetTeamsReq;
import com.rivers.nba.GetTeamsRes;
import com.rivers.nba.TeamInfo;
import com.rivers.nba.TeamLeaderGroup;
import com.rivers.nba.TeamLeaderPlayer;
import com.rivers.nba.TeamStatLine;
import com.rivers.nba.entity.PlayerSeasonStat;
import com.rivers.nba.entity.Team;
import com.rivers.nba.entity.TimerPlayer;
import com.rivers.nba.repository.PlayerRepository;
import com.rivers.nba.repository.PlayerSeasonStatsRepository;
import com.rivers.nba.repository.TeamRepository;
import com.rivers.nba.service.ITeamService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import static com.rivers.core.util.ValueUtils.defaultDouble;
import static com.rivers.core.util.ValueUtils.defaultInt;
import static com.rivers.core.util.ValueUtils.defaultLong;
import static com.rivers.core.util.ValueUtils.defaultString;

/**
 * <p>
 * 球队信息表 服务实现类
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
@Slf4j
@Service
public class TeamServiceImpl implements ITeamService {

    @Value("${nba.key}")
    private String nbaKey;

    @Value("${nba.url}")
    private String nbaUrl;

    private final TeamRepository teamRepository;

    private final PlayerSeasonStatsRepository playerSeasonStatsRepository;

    private final PlayerRepository playerRepository;

    private final WebClientUtil webClientUtil;

    private final TransactionalOperator txOperator;

    public TeamServiceImpl(TeamRepository teamRepository,
                           PlayerSeasonStatsRepository playerSeasonStatsRepository,
                           PlayerRepository playerRepository,
                           WebClientUtil webClientUtil,
                           TransactionalOperator txOperator) {
        this.teamRepository = teamRepository;
        this.playerSeasonStatsRepository = playerSeasonStatsRepository;
        this.playerRepository = playerRepository;
        this.webClientUtil = webClientUtil;
        this.txOperator = txOperator;
    }

    @Override
    public Mono<ResultVO<Void>> syncTeams() {
        // 外部 HTTP 必须在事务外；落库替换用响应式事务包裹，避免长时间占用连接/锁
        return webClientUtil.get(nbaUrl + "teams?key=" + nbaKey)
                .map(result -> {
                    log.info("teams result length:{}", StringUtils.length(result));
                    return Optional.of(result)
                            .map(i -> {
                                List<Team> teams = JsonUtils.readList(i, Team.class);
                                return teams.stream()
                                        .map(t -> {
                                            Team team = new Team();
                                            BeanUtils.copyProperties(t, team);
                                            team.setCreateUser("system");
                                            team.setUpdateUser("system");
                                            return team;
                                        })
                                        .toList();
                            }).orElse(null);
                })
                .flatMap(teams -> {
                    if (CollectionUtils.isEmpty(teams)) {
                        return Mono.just(ResultVO.ok());
                    }
                    Mono<Void> replace = teamRepository.countByName("")
                            .flatMap(count -> count > 0
                                    ? teamRepository.logicDeleteAll().then()
                                    : Mono.empty())
                            .thenMany(teamRepository.saveAll(teams))
                            .then();
                    return txOperator.transactional(replace).thenReturn(ResultVO.ok());
                });
    }

    @Override
    public Mono<ResultVO<GetTeamsRes>> getTeamPage(GetTeamsReq req) {
        int currentPage = PageUtils.page(req.getCurrentPage());
        int pageSize = PageUtils.size(req.getPageSize());
        String name = StringUtils.defaultIfBlank(req.getName(), "");
        long offset = PageUtils.offset(currentPage, pageSize);
        return teamRepository.countByName(name)
                .flatMap(total -> {
                    if (total == 0) {
                        return Mono.just(ResultVO.ok(GetTeamsRes.newBuilder().getDefaultInstanceForType()));
                    }
                    return teamRepository.pageByName(name, pageSize, offset)
                            .map(this::toProto)
                            .collectList()
                            .map(list -> GetTeamsRes.newBuilder()
                                    .setTotal(total)
                                    .addAllTeams(list)
                                    .build())
                            .map(ResultVO::ok);
                });
    }

    @Override
    public Mono<ResultVO<GetTeamDetailRes>> getTeamDetail(GetTeamDetailReq req) {
        return teamRepository.findByTeamId(req.getTeamId())
                .map(i -> ResultVO.ok(GetTeamDetailRes.newBuilder().setTeam(toProto(i)).build()))
                .defaultIfEmpty(ResultVO.ok(GetTeamDetailRes.newBuilder().getDefaultInstanceForType()));
    }

    /**
     * 球队赛季数据：按球员赛季统计聚合出球队场均/总计，并与联盟其余球队对比计算排名与联盟平均
     */
    @Override
    public Mono<ResultVO<GetTeamSeasonStatsRes>> getTeamSeasonStats(GetTeamSeasonStatsReq req) {
        Mono<Integer> seasonMono = req.getSeason() > 0
                ? Mono.just(req.getSeason())
                : playerSeasonStatsRepository.latestSeason();
        return seasonMono
                .flatMap(season -> teamRepository.findByTeamId(req.getTeamId())
                        .flatMap(team -> Mono.zip(
                                        playerSeasonStatsRepository.findBySeason(season).collectList(),
                                        playerRepository.pageByName("", req.getTeamId(), 200, 0).collectList())
                                .map(tuple -> buildTeamSeasonStats(team, season,
                                        tuple.getT1(), tuple.getT2())))
                        .switchIfEmpty(Mono.just(ResultVO.<GetTeamSeasonStatsRes>fail("球队不存在"))))
                .onErrorResume(e -> {
                    log.error("加载球队赛季数据失败: teamId={}", req.getTeamId(), e);
                    return Mono.just(ResultVO.fail("加载球队数据失败"));
                });
    }

    private static ResultVO<GetTeamSeasonStatsRes> buildTeamSeasonStats(Team team, int season,
                                                                        List<PlayerSeasonStat> rows,
                                                                        List<TimerPlayer> players) {
        Map<String, TeamAgg> aggs = new HashMap<>();
        for (PlayerSeasonStat row : rows) {
            if (StringUtils.isBlank(row.getTeam())) {
                continue;
            }
            aggs.computeIfAbsent(row.getTeam(), key -> new TeamAgg()).add(row);
        }
        String teamKey = defaultString(team.getKey());
        TeamAgg target = aggs.getOrDefault(teamKey, new TeamAgg());
        if (target.games <= 0) {
            // 没有有效出场数据时不计算排名/联盟对比，避免返回“全 0 的第 1 名”
            return ResultVO.ok(GetTeamSeasonStatsRes.newBuilder()
                    .setSeason(season)
                    .setTeam(teamKey)
                    .build());
        }
        List<TeamStatLine> lines = new ArrayList<>(7);
        lines.add(statLine("points", "得分", target.pointsAvg(), aggs, TeamAgg::pointsAvg, false,
                target.points, agg -> agg.points));
        lines.add(statLine("rebounds", "篮板", target.reboundsAvg(), aggs, TeamAgg::reboundsAvg, false,
                target.rebounds, agg -> agg.rebounds));
        lines.add(statLine("assists", "助攻", target.assistsAvg(), aggs, TeamAgg::assistsAvg, false,
                target.assists, agg -> agg.assists));
        lines.add(statLine("steals", "抢断", target.stealsAvg(), aggs, TeamAgg::stealsAvg, false,
                target.steals, agg -> agg.steals));
        lines.add(statLine("blocks", "盖帽", target.blocksAvg(), aggs, TeamAgg::blocksAvg, false,
                target.blocks, agg -> agg.blocks));
        lines.add(statLine("threePointersMade", "三分命中", target.threesAvg(), aggs,
                TeamAgg::threesAvg, false, target.threes, agg -> agg.threes));
        lines.add(statLine("fieldGoalPct", "投篮命中率", target.fgPct(), aggs, TeamAgg::fgPct, true,
                target.fgPct(), TeamAgg::fgPct));

        Map<Long, String> photos = players.stream()
                .filter(player -> player.getPlayerId() != null)
                .collect(Collectors.toMap(player -> player.getPlayerId().longValue(),
                        player -> defaultString(player.getPhotoUrl()), (first, second) -> first));
        List<TeamLeaderGroup> groups = new ArrayList<>(3);
        groups.add(leaderGroup("points", "场均得分", teamKey, rows, photos,
                row -> defaultDouble(row.getPoints())));
        groups.add(leaderGroup("rebounds", "场均篮板", teamKey, rows, photos,
                row -> defaultDouble(row.getRebounds())));
        groups.add(leaderGroup("assists", "场均助攻", teamKey, rows, photos,
                row -> defaultDouble(row.getAssists())));
        groups.add(leaderGroup("steals", "场均抢断", teamKey, rows, photos,
                row -> defaultDouble(row.getSteals())));
        groups.add(leaderGroup("blocks", "场均盖帽", teamKey, rows, photos,
                row -> defaultDouble(row.getBlockedShots())));
        return ResultVO.ok(GetTeamSeasonStatsRes.newBuilder()
                .setSeason(season)
                .setTeam(teamKey)
                .setGames(target.games)
                .addAllLines(lines)
                .addAllLeaders(groups)
                .build());
    }

    /**
     * 队内前五：按场均数值排序，头像取球员表最新照片（缺失时前端展示首字母）
     */
    private static TeamLeaderGroup leaderGroup(String statType, String label, String teamKey,
                                               List<PlayerSeasonStat> rows, Map<Long, String> photos,
                                               ToDoubleFunction<PlayerSeasonStat> totalMetric) {
        List<PlayerSeasonStat> sorted = rows.stream()
                .filter(row -> teamKey.equals(defaultString(row.getTeam())))
                .filter(row -> defaultInt(row.getGames()) > 0)
                .sorted(Comparator.comparingDouble((PlayerSeasonStat row) ->
                        totalMetric.applyAsDouble(row) / defaultInt(row.getGames())).reversed())
                .limit(5)
                .toList();
        List<TeamLeaderPlayer> leaders = new ArrayList<>(sorted.size());
        int rank = 1;
        for (PlayerSeasonStat row : sorted) {
            long playerId = defaultLong(row.getPlayerId());
            int games = defaultInt(row.getGames());
            leaders.add(TeamLeaderPlayer.newBuilder()
                    .setRank(rank++)
                    .setPlayerId(playerId)
                    .setName(defaultString(row.getPlayerName()))
                    .setPosition(defaultString(row.getPosition()))
                    .setGames(games)
                    .setValue(totalMetric.applyAsDouble(row) / games)
                    .setPhotoUrl(photos.getOrDefault(playerId, ""))
                    .build());
        }
        return TeamLeaderGroup.newBuilder()
                .setStatType(statType)
                .setLabel(label)
                .addAllPlayers(leaders)
                .build();
    }

    private static TeamStatLine statLine(String key, String label, double value,
                                         Map<String, TeamAgg> aggs, ToDoubleFunction<TeamAgg> metric,
                                         boolean percentage, double total,
                                         ToDoubleFunction<TeamAgg> totalMetric) {
        long better = aggs.values().stream()
                .mapToDouble(metric)
                .filter(other -> other > value + 1e-9)
                .count();
        double leagueAvg = percentage
                ? aggs.values().stream().mapToDouble(TeamAgg::fgPct).average().orElse(0)
                : aggs.values().stream().filter(agg -> agg.games > 0)
                .mapToDouble(metric).average().orElse(0);
        double leagueMax = aggs.values().stream().mapToDouble(metric).max().orElse(0);
        double leagueMaxTotal = percentage
                ? leagueMax
                : aggs.values().stream().mapToDouble(totalMetric).max().orElse(0);
        return TeamStatLine.newBuilder()
                .setKey(key)
                .setLabel(label)
                .setValue(value)
                .setRank((int) better + 1)
                .setLeagueAvg(leagueAvg)
                .setPercentage(percentage)
                .setTotal(total)
                .setLeagueMax(leagueMax)
                .setLeagueMaxTotal(leagueMaxTotal)
                .build();
    }

    /**
     * 球队聚合：球员数据为赛季总计，球队场均 = 总计 / 球队出场数（取球员最多出场数）
     */
    private static final class TeamAgg {

        private int games;
        private double points;
        private double rebounds;
        private double assists;
        private double steals;
        private double blocks;
        private double threes;
        private double fieldGoalsMade;
        private double fieldGoalsAttempted;

        void add(PlayerSeasonStat row) {
            games = Math.max(games, defaultInt(row.getGames()));
            points += defaultDouble(row.getPoints());
            rebounds += defaultDouble(row.getRebounds());
            assists += defaultDouble(row.getAssists());
            steals += defaultDouble(row.getSteals());
            blocks += defaultDouble(row.getBlockedShots());
            threes += defaultDouble(row.getThreePointersMade());
            fieldGoalsMade += defaultDouble(row.getFieldGoalsMade());
            fieldGoalsAttempted += defaultDouble(row.getFieldGoalsAttempted());
        }

        double pointsAvg() {
            return avg(points);
        }

        double reboundsAvg() {
            return avg(rebounds);
        }

        double assistsAvg() {
            return avg(assists);
        }

        double stealsAvg() {
            return avg(steals);
        }

        double blocksAvg() {
            return avg(blocks);
        }

        double threesAvg() {
            return avg(threes);
        }

        double fgPct() {
            return fieldGoalsAttempted > 0 ? fieldGoalsMade / fieldGoalsAttempted * 100 : 0;
        }

        private double avg(double total) {
            return games > 0 ? total / games : 0;
        }
    }

    /**
     * 实体转 proto 消息
     */
    private TeamInfo toProto(Team t) {
        return TeamInfo.newBuilder()
                .setTeamId(defaultInt(t.getTeamId()))
                .setKey(defaultString(t.getKey()))
                .setActive(Boolean.TRUE.equals(t.getActive()))
                .setCity(defaultString(t.getCity()))
                .setName(defaultString(t.getName()))
                .setLeagueId(defaultInt(t.getLeagueId()))
                .setStadiumId(defaultInt(t.getStadiumId()))
                .setConference(defaultString(t.getConference()))
                .setDivision(defaultString(t.getDivision()))
                .setPrimaryColor(defaultString(t.getPrimaryColor()))
                .setSecondaryColor(defaultString(t.getSecondaryColor()))
                .setTertiaryColor(defaultString(t.getTertiaryColor()))
                .setQuaternaryColor(defaultString(t.getQuaternaryColor()))
                .setWikipediaLogoUrl(defaultString(t.getWikipediaLogoUrl()))
                .setGlobalTeamId(defaultInt(t.getGlobalTeamId()))
                .setNbaDotComTeamId(defaultInt(t.getNbaDotComTeamId()))
                .setHeadCoach(defaultString(t.getHeadCoach()))
                .build();
    }
}
