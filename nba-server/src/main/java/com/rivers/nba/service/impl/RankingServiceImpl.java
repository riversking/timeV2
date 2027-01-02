package com.rivers.nba.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.rivers.core.vo.ResultVO;
import com.rivers.nba.*;
import com.rivers.nba.client.EspnRankingClient;
import com.rivers.nba.client.EspnRankingClient.EspnPlayerStat;
import com.rivers.nba.client.EspnRankingClient.EspnTeamStanding;
import com.rivers.nba.client.EspnScoreboardClient;
import com.rivers.nba.entity.PlayerLeagueStat;
import com.rivers.nba.entity.PlayerSeasonStat;
import com.rivers.nba.entity.Team;
import com.rivers.nba.entity.TimerPlayer;
import com.rivers.nba.repository.*;
import com.rivers.nba.support.*;
import com.rivers.nba.service.ILeagueCompareService;
import com.rivers.nba.service.IRankingService;
import com.rivers.nba.model.StandingRow;
import com.rivers.nba.record.*;
import com.rivers.nba.utils.*;
import com.rivers.nba.support.RankingProtoMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.rivers.core.util.ValueUtils.defaultInt;
import static com.rivers.core.util.ValueUtils.defaultString;
import static com.rivers.nba.support.RankingDailySupport.*;
import static com.rivers.nba.support.RankingSeasonSupport.*;

/**
 * <p>
 * 排行榜 服务实现类（数据源 ESPN，落库优先）
 * 排名数据由定时任务（syncRankingsTask）每天拉取两次落库，展示接口直接读库；
 * 库内无数据时才实时拉取 ESPN（含赛季回落），拿到数据后异步落库。
 * 球队维度（teamId/城市/队名/东西部/赛区）取库内 team 表（ESPN 不提供赛区），
 * 战绩与得失分取 ESPN standings；球员统计取 ESPN byathlete，按姓名映射库内 player_id
 * 以保留头像与球员链接，未匹配到时回退 ESPN 球员 ID。
 * 球队排名自算东西部/分区名次；球员数据排名按场均数值排序，命中率由命中/出手自算。
 * 当前赛季尚无比赛数据时自动回落到上一赛季（库内有历史赛季时读库回落，避免无效上游调用）。
 * </p>
 *
 * @author rivers
 * @since 2026-10-15
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RankingServiceImpl implements IRankingService {

    /**
     * 上游赛季标记为结束年份（2027 = 2026-27 赛季），7 月后进入新赛季
     */
    private static final int SEASON_SWITCH_MONTH = 7;
    /**
     * 实时拉取的兜底缓存有效期：库内无数据时避免同一实例反复打上游
     */
    private static final long CACHE_MILLIS = 10 * 60 * 1000L;
    private static final int DEFAULT_LEADER_LIMIT = 20;
    private static final int MAX_LEADER_LIMIT = 50;
    private static final List<String> SUPPORTED_STATS = List.of(
            "points", "rebounds", "assists", "steals", "blocks", "threePointers", "fieldGoalPercentage");

    /**
     * 每日最佳：默认从美东今日起向前回看的天数（无完赛比赛时逐日回溯）
     */
    private static final int MAX_DAILY_LOOKBACK_DAYS = 7;
    private static final int TEAM_LEADER_LIMIT = 5;
    /**
     * 球员详情可回溯的赛季数（含当季），历史赛季只在库内缺失时回填
     */
    private static final int SEASON_HISTORY_RANGE = 10;
    private static final ZoneId GAME_ZONE = ZoneId.of("America/New_York");
    private static final DateTimeFormatter DAY_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final AtomicReference<CachedStandings> standingsCache = new AtomicReference<>();

    private final AtomicReference<CachedLeaders> leadersCache = new AtomicReference<>();

    private final Cache<String, CachedDaily> dailyCache = Caffeine.newBuilder()
            .maximumSize(64)
            .expireAfterWrite(Duration.ofMillis(CACHE_MILLIS))
            .build();

    private final PlayerRepository playerRepository;

    private final TeamRepository teamRepository;

    private final TeamStandingsRepository teamStandingsRepository;

    private final PlayerSeasonStatsRepository playerSeasonStatsRepository;

    private final PlayerSeasonHistoryRepository playerSeasonHistoryRepository;

    private final ILeagueCompareService leagueCompareService;

    private final EspnRankingClient espnRankingClient;

    private final EspnScoreboardClient espnScoreboardClient;

    private final TransactionalOperator transactionalOperator;

    @Override
    public Mono<ResultVO<GetTeamStandingsRes>> getTeamStandings(GetTeamStandingsReq req) {
        int requested = resolveSeason(req.getSeason());
        return loadStandings(requested)
                .map(data -> ResultVO.ok(buildStandingsRes(data)))
                .onErrorResume(e -> {
                    log.error("获取球队排名失败: {}", e.getMessage());
                    return Mono.just(ResultVO.ok(GetTeamStandingsRes.newBuilder().setSeason(requested).build()));
                });
    }

    @Override
    public Mono<ResultVO<GetPlayerStatLeadersRes>> getPlayerStatLeaders(GetPlayerStatLeadersReq req) {
        String statType = StringUtils.trimToEmpty(req.getStatType());
        if (!SUPPORTED_STATS.contains(statType)) {
            return Mono.just(ResultVO.fail("不支持的统计类型: " + statType));
        }
        int requested = resolveSeason(req.getSeason());
        int limit = resolveLimit(req.getLimit());
        return loadPlayerStats(requested)
                .flatMap(data -> buildLeadersRes(data, statType, limit))
                .map(ResultVO::ok)
                .onErrorResume(e -> {
                    log.error("获取球员数据排名失败: {}", e.getMessage());
                    return Mono.just(ResultVO.ok(GetPlayerStatLeadersRes.newBuilder()
                            .setSeason(requested).setStatType(statType).build()));
                });
    }

    /**
     * 每日最佳：聚合指定比赛日（缺省为最近一个有完赛的比赛日）全部完赛比赛的球员与球队单场数据，
     * 按所选统计类型降序取前 limit（球队固定前 {@link #TEAM_LEADER_LIMIT}）
     */
    @Override
    public Mono<ResultVO<GetDailyLeadersRes>> getDailyLeaders(GetDailyLeadersReq req) {
        String statType = StringUtils.defaultIfBlank(StringUtils.trimToEmpty(req.getStatType()), "points");
        if (!SUPPORTED_STATS.contains(statType)) {
            return Mono.just(ResultVO.fail("不支持的统计类型: " + statType));
        }
        int limit = resolveLimit(req.getLimit());
        return loadDailyLeaders(StringUtils.trimToEmpty(req.getDate()), statType, limit)
                .map(ResultVO::ok)
                .onErrorResume(e -> {
                    log.error("获取每日最佳失败: {}", e.getMessage());
                    return Mono.just(ResultVO.ok(GetDailyLeadersRes.getDefaultInstance()));
                });
    }

    /**
     * 球员单赛季数据：读库优先（按赛季倒序）；库内无该球员任何赛季数据时
     * 实时拉取当季 ESPN 统计，按姓名匹配后落库并返回。
     * 联盟对比取同步时预计算的对比表，请求链路不做任何聚合
     */
    @Override
    public Mono<ResultVO<GetPlayerSeasonStatsRes>> getPlayerSeasonStats(GetPlayerSeasonStatsReq req) {
        long playerId = req.getPlayerId();
        return playerSeasonStatsRepository.findByPlayerId(playerId)
                .collectList()
                .flatMap(rows -> rows.isEmpty() ? fetchPlayerSeasonStats(playerId) : Mono.just(rows))
                .flatMap(rows -> buildSeasonStatsRes(playerId, rows))
                .map(ResultVO::ok)
                .onErrorResume(e -> {
                    log.error("获取球员赛季数据失败: playerId={}, error={}", playerId, e.getMessage());
                    return Mono.just(ResultVO.ok(GetPlayerSeasonStatsRes.getDefaultInstance()));
                });
    }

    /**
     * 组装赛季数据：对比行来自预计算表，历年数据来自 player_season_history，
     * 两者均为库内读取，按赛季归组后填充
     */
    private Mono<GetPlayerSeasonStatsRes> buildSeasonStatsRes(long playerId, List<PlayerSeasonStat> rows) {
        Mono<Map<Integer, Collection<PlayerLeagueStat>>> compareMono = leagueCompareService.findByPlayerId(playerId)
                .collectMultimap(row -> defaultInt(row.getSeason()), Function.identity());
        Mono<List<PlayerSeasonHistoryInfo>> historyMono = playerSeasonHistoryRepository.findByPlayerId(playerId)
                .map(RankingProtoMapper::toHistoryInfo)
                .collectList()
                .onErrorResume(e -> {
                    log.warn("读取球员历年数据失败: playerId={}, error={}", playerId, e.getMessage());
                    return Mono.just(List.of());
                });
        return Mono.zip(compareMono, historyMono)
                .map(data -> GetPlayerSeasonStatsRes.newBuilder()
                        .addAllSeasons(rows.stream()
                                .map(row -> RankingProtoMapper.toSeasonInfo(row,
                                        data.getT1().getOrDefault(defaultInt(row.getSeason()), List.of())))
                                .toList())
                        .addAllHistory(data.getT2())
                        .build());
    }

    /**
     * 库内无数据时的兜底：拉取当季全联盟统计，按归一姓名匹配该球员后落库（只 upsert 本人行，不整季替换）
     */
    private Mono<List<PlayerSeasonStat>> fetchPlayerSeasonStats(long playerId) {
        return playerRepository.findByPlayerId(playerId)
                .flatMap(player -> {
                    int season = resolveSeason(0);
                    String name = normalizeName(player.getFirstName() + " " + player.getLastName());
                    return espnRankingClient.fetchPlayerStats(season)
                            .flatMap(rows -> {
                                List<PlayerStatRow> matched = rows.stream()
                                        .filter(row -> name.equals(normalizeName(row.athlete().name())))
                                        .map(row -> new PlayerStatRow(playerId, row.athlete().name(), row.team(),
                                                StringUtils.defaultIfBlank(player.getPosition(), row.position()),
                                                row.games(), row.points(), row.rebounds(), row.assists(),
                                                row.steals(), row.blocks(), row.threePointersMade(),
                                                row.fieldGoalsMade(), row.fieldGoalsAttempted()))
                                        .toList();
                                if (matched.isEmpty()) {
                                    return Mono.just(List.<PlayerSeasonStat>of());
                                }
                                return savePlayerSeasonRows(season, matched)
                                        .then(leagueCompareService.rebuildSeason(season))
                                        .thenReturn(matched.stream()
                                                .map(row -> toPlayerStatEntity(season, row))
                                                .toList());
                            });
                })
                .defaultIfEmpty(List.of());
    }

    /**
     * 只写入单个球员的赛季行（兜底链路，不能整季替换，避免覆盖同赛季其他球员）
     */
    private Mono<Void> savePlayerSeasonRows(int season, List<PlayerStatRow> rows) {
        return Flux.fromIterable(rows)
                .concatMap(row -> playerSeasonStatsRepository.upsert(toPlayerStatEntity(season, row)))
                .then()
                .doOnError(e -> log.warn("球员赛季数据落库失败: {}", e.getMessage()))
                .onErrorResume(e -> Mono.empty());
    }

    /**
     * 同步排名数据落库（定时任务入口）：球队排名与球员统计分别拉取并整季替换库内数据
     */
    @Override
    public Mono<ResultVO<Void>> syncRankings() {
        int season = resolveSeason(0);
        return fetchStandings(season)
                .flatMap(data -> saveStandings(data.resolvedSeason(), data.rows()))
                .then(fetchPlayerStats(season)
                        .flatMap(data -> savePlayerStats(data.resolvedSeason(), data.rows())))
                .then(Mono.just(ResultVO.<Void>ok()))
                .onErrorResume(e -> {
                    log.error("同步排名数据失败: {}", e.getMessage());
                    return Mono.just(ResultVO.<Void>fail("同步排名数据失败: " + e.getMessage()));
                });
    }

    /**
     * 同步球员赛季数据落库（定时任务入口）：当季每次整季刷新；历史赛季仅在库内缺失时回填，
     * 回填完成后不再产生上游请求。历史赛季按由近及远补齐，保证近期赛季最先可用
     */
    @Override
    public Mono<ResultVO<Void>> syncPlayerSeasonStats() {
        int current = resolveSeason(0);
        int start = Math.max(1, current - SEASON_HISTORY_RANGE + 1);
        int historyCount = Math.max(0, current - start);
        return loadPlayerIndex()
                .flatMap(index -> syncSeason(current, index)
                        .thenMany(Flux.range(0, historyCount)
                                .concatMap(offset -> backfillSeason(current - 1 - offset, index)))
                        .then(Mono.just(ResultVO.<Void>ok())))
                .onErrorResume(e -> {
                    log.error("同步球员赛季数据失败: {}", e.getMessage());
                    return Mono.just(ResultVO.<Void>fail("同步球员赛季数据失败: " + e.getMessage()));
                });
    }

    /**
     * 当季整季刷新（ESPN 拉取失败时保留库内旧数据）
     */
    private Mono<Void> syncSeason(int season, Map<String, LocalPlayer> index) {
        return fetchAndSaveSeason(season, index)
                .doOnError(e -> log.warn("球员赛季数据同步失败: season={}, error={}", season, e.getMessage()))
                .onErrorResume(e -> Mono.empty());
    }

    /**
     * 历史赛季回填：库内已有该赛季数据则跳过
     */
    private Mono<Void> backfillSeason(int season, Map<String, LocalPlayer> index) {
        return playerSeasonStatsRepository.countBySeason(season)
                .flatMap(count -> count > 0 ? Mono.empty() : fetchAndSaveSeason(season, index))
                .doOnError(e -> log.warn("球员赛季数据回填失败: season={}, error={}", season, e.getMessage()))
                .onErrorResume(e -> Mono.empty());
    }

    private Mono<Void> fetchAndSaveSeason(int season, Map<String, LocalPlayer> index) {
        return espnRankingClient.fetchPlayerStats(season)
                .flatMap(rows -> {
                    if (rows.isEmpty()) {
                        return Mono.empty();
                    }
                    log.info("同步球员赛季数据: season={}, rows={}", season, rows.size());
                    return savePlayerStats(season, toPlayerStatRows(rows, index));
                });
    }


    /**
     * 历年数据落库为赛季合计，出参统一换算为场均与百分比（命中率由命中/出手自算）
     */


    /**
     * 加载每日最佳：按比赛日缓存 10 分钟（完赛后的比赛数据当日不再变化），排序在出参时按统计类型计算
     */
    private Mono<GetDailyLeadersRes> loadDailyLeaders(String requestedDate, String statType, int limit) {
        CachedDaily cached = dailyCache.getIfPresent(requestedDate);
        if (cached != null) {
            return Mono.just(buildDailyRes(new DailyResInput(cached.date(), cached.rows(), cached.teams(),
                    statType, limit)));
        }
        LocalDate explicitDay = parseDay(requestedDate);
        LocalDate start = explicitDay != null ? explicitDay : LocalDate.now(GAME_ZONE);
        return fetchDailyBoxes(start, explicitDay != null, 0)
                .flatMap(dayBoxes -> dayBoxes.boxes().isEmpty()
                        ? Mono.just(new DailyData(dayBoxes.day(), List.of(), List.of()))
                        : loadPlayerIndex().map(index -> new DailyData(dayBoxes.day(),
                                toDailyRows(dayBoxes.boxes(), index), toDailyTeams(dayBoxes.boxes()))))
                .doOnNext(data -> {
                    if (!data.rows().isEmpty()) {
                        dailyCache.put(requestedDate, new CachedDaily(data.day().format(DAY_FORMATTER),
                                data.rows(), data.teams()));
                    }
                })
                .map(data -> buildDailyRes(new DailyResInput(data.day().format(DAY_FORMATTER),
                        data.rows(), data.teams(), statType, limit)));
    }

    /**
     * 拉取比赛日球员数据：无完赛比赛且未指定日期时向前回溯，最多 {@link #MAX_DAILY_LOOKBACK_DAYS} 天
     */
    private Mono<DayBoxes> fetchDailyBoxes(LocalDate day, boolean explicit, int attempts) {
        return espnScoreboardClient.fetchDayBoxes(day.format(DAY_FORMATTER))
                .map(boxes -> new DayBoxes(day, boxes))
                .flatMap(data -> {
                    if (!data.boxes().isEmpty() || explicit || attempts >= MAX_DAILY_LOOKBACK_DAYS) {
                        return Mono.just(data);
                    }
                    return fetchDailyBoxes(day.minusDays(1), false, attempts + 1);
                });
    }

    /**
     * 加载球队排名：读库优先（指定赛季 → 库内最新赛季回落），库内无任何数据时实时拉取并异步落库
     */
    private Mono<StandingsData> loadStandings(int requested) {
        return readStandings(requested)
                .switchIfEmpty(Mono.defer(() -> fetchStandings(requested)
                        .map(data -> {
                            // 实时拉到的数据异步落库，后续请求直接读库
                            saveStandingsAsync(data.resolvedSeason(), data.rows());
                            return data;
                        })));
    }

    /**
     * 读库：指定赛季有数据直接返回；无数据且库内存在更早赛季时回落（赛季切换窗口，避免打上游）
     */
    private Mono<StandingsData> readStandings(int requested) {
        return teamStandingsRepository.findBySeason(requested)
                .map(RankingSeasonSupport::toStandingRow)
                .collectList()
                .flatMap(rows -> {
                    if (!rows.isEmpty()) {
                        return Mono.just(new StandingsData(requested, rows));
                    }
                    return teamStandingsRepository.latestSeason()
                            .filter(latest -> latest > 0 && latest < requested)
                            .flatMap(latest -> teamStandingsRepository.findBySeason(latest)
                                    .map(RankingSeasonSupport::toStandingRow)
                                    .collectList()
                                    .map(prevRows -> new StandingsData(latest, prevRows)));
                });
    }

    private Mono<StandingsData> fetchStandings(int requested) {
        CachedStandings cached = standingsCache.get();
        if (cached != null && cached.requestedSeason() == requested
                && System.currentTimeMillis() - cached.time() < CACHE_MILLIS) {
            return Mono.just(cached.data());
        }
        return loadTeams()
                .flatMap(teams -> espnRankingClient.fetchStandings(requested)
                        .flatMap(rows -> resolveStandings(rows, requested, teams)))
                .doOnNext(data -> {
                    if (!data.rows().isEmpty()) {
                        standingsCache.set(new CachedStandings(requested, data, System.currentTimeMillis()));
                    }
                });
    }

    /**
     * 当前赛季尚无比赛数据时回落到上一赛季（新赛季开赛前 ESPN 全为 0 胜 0 负）
     */
    private Mono<StandingsData> resolveStandings(List<EspnTeamStanding> rows, int requested,
                                                 Map<String, Team> teams) {
        if (hasPlayedGames(rows) || requested <= 1) {
            return Mono.just(new StandingsData(requested, toStandingRows(rows, teams)));
        }
        log.info("球队战绩赛季 {} 暂无比赛数据，回落到赛季 {}", requested, requested - 1);
        return espnRankingClient.fetchStandings(requested - 1)
                .map(prev -> new StandingsData(requested - 1, toStandingRows(prev, teams)));
    }

    private Mono<LeadersData> loadPlayerStats(int requested) {
        return readPlayerStats(requested)
                .switchIfEmpty(Mono.defer(() -> fetchPlayerStats(requested)
                        .map(data -> {
                            savePlayerStatsAsync(data.resolvedSeason(), data.rows());
                            return data;
                        })));
    }

    private Mono<LeadersData> readPlayerStats(int requested) {
        return playerSeasonStatsRepository.findBySeason(requested)
                .map(RankingSeasonSupport::toPlayerStatRow)
                .collectList()
                .flatMap(rows -> {
                    if (!rows.isEmpty()) {
                        return Mono.just(new LeadersData(requested, rows));
                    }
                    return playerSeasonStatsRepository.latestSeason()
                            .filter(latest -> latest > 0 && latest < requested)
                            .flatMap(latest -> playerSeasonStatsRepository.findBySeason(latest)
                                    .map(RankingSeasonSupport::toPlayerStatRow)
                                    .collectList()
                                    .map(prevRows -> new LeadersData(latest, prevRows)));
                });
    }

    private Mono<LeadersData> fetchPlayerStats(int requested) {
        CachedLeaders cached = leadersCache.get();
        if (cached != null && cached.requestedSeason() == requested
                && System.currentTimeMillis() - cached.time() < CACHE_MILLIS) {
            return Mono.just(cached.data());
        }
        return loadPlayerIndex()
                .flatMap(index -> espnRankingClient.fetchPlayerStats(requested)
                        .flatMap(rows -> resolveLeaders(rows, requested, index)))
                .doOnNext(data -> {
                    if (!data.rows().isEmpty()) {
                        leadersCache.set(new CachedLeaders(requested, data, System.currentTimeMillis()));
                    }
                });
    }

    private Mono<LeadersData> resolveLeaders(List<EspnPlayerStat> rows, int requested,
                                             Map<String, LocalPlayer> index) {
        if (hasStatsGames(rows) || requested <= 1) {
            return Mono.just(new LeadersData(requested, toPlayerStatRows(rows, index)));
        }
        log.info("球员统计赛季 {} 暂无出场数据，回落到赛季 {}", requested, requested - 1);
        return espnRankingClient.fetchPlayerStats(requested - 1)
                .map(prev -> new LeadersData(requested - 1, toPlayerStatRows(prev, index)));
    }

    private void saveStandingsAsync(int season, List<StandingRow> rows) {
        saveStandings(season, rows)
                .doOnError(e -> log.warn("球队排名落库失败: {}", e.getMessage()))
                .onErrorResume(e -> Mono.empty())
                .subscribe();
    }

    private void savePlayerStatsAsync(int season, List<PlayerStatRow> rows) {
        savePlayerStats(season, rows)
                .doOnError(e -> log.warn("球员统计落库失败: {}", e.getMessage()))
                .onErrorResume(e -> Mono.empty())
                .subscribe();
    }

    /**
     * 整季替换：先清理该赛季旧行再写入，避免数据源切换后旧球员 ID 残留；
     * 删除与写入必须同一事务，任一写入失败回滚并保留旧数据
     */
    private Mono<Void> saveStandings(int season, List<StandingRow> rows) {
        if (rows.isEmpty()) {
            return Mono.empty();
        }
        return transactionalOperator.transactional(
                teamStandingsRepository.deleteBySeason(season)
                        .thenMany(Flux.fromIterable(rows)
                                .concatMap(row -> teamStandingsRepository.upsert(toStandingEntity(season, row))))
                        .then());
    }

    /**
     * 整季替换球员统计后重算该赛季的联盟对比（对比行随统计一起预计算落库）；
     * 统计删除/写入与对比重算同一事务，对比失败则整体回滚，避免统计与对比不一致
     */
    private Mono<Void> savePlayerStats(int season, List<PlayerStatRow> rows) {
        if (rows.isEmpty()) {
            return Mono.empty();
        }
        return transactionalOperator.transactional(
                playerSeasonStatsRepository.deleteBySeason(season)
                        .thenMany(Flux.fromIterable(rows)
                                .concatMap(row -> playerSeasonStatsRepository.upsert(toPlayerStatEntity(season, row))))
                        .then(leagueCompareService.rebuildSeasonStrict(season)));
    }

    /**
     * 库内球队主数据（ESPN 只提供战绩，城市/队名/东西部/赛区以库内 team 表为准）
     */
    private Mono<Map<String, Team>> loadTeams() {
        return teamRepository.findAll()
                .filter(team -> defaultInt(team.getIsDeleted()) == 0 && StringUtils.isNotBlank(team.getKey()))
                .collectList()
                .map(teams -> teams.stream()
                        .collect(Collectors.toMap(Team::getKey, Function.identity(), (first, second) -> first)));
    }

    /**
     * 库内球员索引：姓名归一后映射到 player_id，优先保留有 NBA 官方头像的记录
     * （同一球员可能因历史同步存在多条记录）
     */
    private Mono<Map<String, LocalPlayer>> loadPlayerIndex() {
        return playerRepository.findAllActive()
                .collectList()
                .map(players -> {
                    Map<String, LocalPlayer> index = new HashMap<>();
                    Map<String, LocalPlayer> shortNames = new HashMap<>();
                    for (TimerPlayer player : players) {
                        LocalPlayer local = new LocalPlayer(defaultInt(player.getPlayerId()),
                                defaultString(player.getPosition()), defaultString(player.getPhotoUrl()));
                        putPreferred(index, normalizeName(player.getFirstName() + " " + player.getLastName()), local);
                        putPreferred(index, normalizeName(player.getDraftKingsName()), local);
                        // 全名不一致时（如 Alex/Alexandre Sarr）用「姓+队+名首字母」兜底，重名则放弃
                        String shortKey = shortNameKey(player.getFirstName(), player.getLastName(), player.getTeam());
                        if (StringUtils.isNotBlank(shortKey)) {
                            if (shortNames.containsKey(shortKey)) {
                                shortNames.put(shortKey, null);
                            } else {
                                shortNames.put(shortKey, local);
                            }
                        }
                    }
                    shortNames.forEach((key, local) -> {
                        if (local != null) {
                            index.putIfAbsent(key, local);
                        }
                    });
                    return index;
                });
    }

    private static void putPreferred(Map<String, LocalPlayer> index, String key, LocalPlayer candidate) {
        if (StringUtils.isBlank(key)) {
            return;
        }
        LocalPlayer existing = index.get(key);
        if (existing == null || (!hasNbaPhoto(existing.photoUrl()) && hasNbaPhoto(candidate.photoUrl()))) {
            index.put(key, candidate);
        }
    }

    private static boolean hasNbaPhoto(String photoUrl) {
        return Strings.CS.startsWith(photoUrl, "https://cdn.nba.com");
    }


    private Mono<GetPlayerStatLeadersRes> buildLeadersRes(LeadersData data, String statType, int limit) {
        List<PlayerStatLeaderInfo> leaders = rankLeaders(data.rows(), statType, limit);
        return Flux.fromIterable(leaders)
                .concatMap(item -> playerRepository.photoByPlayerId(item.getPlayerId())
                        .defaultIfEmpty("")
                        .map(photo -> item.toBuilder().setPhotoUrl(photo).build()))
                .collectList()
                .map(list -> GetPlayerStatLeadersRes.newBuilder()
                        .setSeason(data.resolvedSeason())
                        .setStatType(statType)
                        .addAllLeaders(list)
                        .addAllTeams(rankTeamLeaders(data.rows(), statType, TEAM_LEADER_LIMIT))
                        .build());
    }

    private static boolean hasPlayedGames(List<EspnTeamStanding> rows) {
        return rows.stream().anyMatch(row -> row.wins() + row.losses() > 0);
    }

    private static boolean hasStatsGames(List<EspnPlayerStat> rows) {
        return rows.stream().anyMatch(row -> row.games() > 0);
    }

    /**
     * 解析有效赛季（非正数时取当前赛季：7 月后进入新赛季）
     */
    private static int resolveSeason(int season) {
        if (season > 0) {
            return season;
        }
        LocalDate now = LocalDate.now();
        return now.getMonthValue() >= SEASON_SWITCH_MONTH ? now.getYear() + 1 : now.getYear();
    }

    /**
     * 解析有效条数（非正数取默认值，超上限截断）
     */
    private static int resolveLimit(int limit) {
        if (limit <= 0) {
            return DEFAULT_LEADER_LIMIT;
        }
        return Math.min(limit, MAX_LEADER_LIMIT);
    }

    private record CachedStandings(int requestedSeason, StandingsData data, long time) {
    }

    private record CachedLeaders(int requestedSeason, LeadersData data, long time) {
    }

    private record DailyData(LocalDate day, List<DailyRow> rows, List<TeamDailyRow> teams) {
    }

    private record CachedDaily(String date, List<DailyRow> rows, List<TeamDailyRow> teams) {
    }
}
