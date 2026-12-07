package com.rivers.nba.service.impl;

import com.rivers.core.util.JsonUtils;
import com.rivers.core.client.WebClientUtil;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.nba.GameDayCount;
import com.rivers.nba.GameDetail;
import com.rivers.nba.GameInfo;
import com.rivers.nba.GetGameCalendarReq;
import com.rivers.nba.GetGameCalendarRes;
import com.rivers.nba.GetGameDetailReq;
import com.rivers.nba.GetGameDetailRes;
import com.rivers.nba.GetGamesReq;
import com.rivers.nba.GetGamesRes;
import com.rivers.nba.HighlightVideo;
import com.rivers.nba.PeriodScore;
import com.rivers.nba.TeamRecordInfo;
import com.rivers.nba.SyncGamesByDateReq;
import com.rivers.nba.SyncGamesBySeasonReq;
import com.rivers.nba.client.EspnScoreboardClient;
import com.rivers.nba.client.EspnScoreboardClient.EspnGame;
import com.rivers.nba.entity.Game;
import com.rivers.nba.entity.GameDetailEntity;
import com.rivers.nba.job.GameDetailSyncJob;
import com.rivers.nba.repository.GameDetailRepository;
import com.rivers.nba.repository.GameRepository;
import com.rivers.nba.repository.TeamRecordRepository;
import com.rivers.nba.service.GameDetailCodec;
import com.rivers.nba.service.IGameService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.rivers.core.util.DateTimeUtils.formatDateTime;
import static com.rivers.core.util.ValueUtils.defaultInt;
import static com.rivers.core.util.ValueUtils.defaultLong;
import static com.rivers.core.util.ValueUtils.defaultString;

/**
 * <p>
 * 比赛信息表 服务实现类
 * </p>
 *
 * @author rivers
 * @since 2026-10-02
 */
@Slf4j
@Service
public class GameServiceImpl implements IGameService {

    private static final int RECENT_LIMIT = 6;

    /** 时间线默认每批条数（请求未指定或非法时兜底） */
    private static final int DEFAULT_TIMELINE_LIMIT = 20;

    private static final String TIMELINE_FORWARD = "forward";

    private static final String TIMELINE_BACKWARD = "backward";

    private static final String STATUS_IN_PROGRESS = "InProgress";

    private static final String STATUS_FINAL = "Final";

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final ZoneId GAME_ZONE = ZoneId.of("America/New_York");

    private static final ZoneId CHINA_ZONE = ZoneId.of("Asia/Shanghai");

    @Value("${nba.key}")
    private String nbaKey;

    @Value("${nba.url}")
    private String nbaUrl;

    private final GameRepository gameRepository;

    private final GameDetailRepository gameDetailRepository;

    private final GameDetailSyncJob gameDetailSyncJob;

    private final WebClientUtil webClientUtil;

    private final EspnScoreboardClient espnScoreboardClient;

    private final TeamRecordRepository teamRecordRepository;

    public GameServiceImpl(GameRepository gameRepository, GameDetailRepository gameDetailRepository,
                           GameDetailSyncJob gameDetailSyncJob,
                           WebClientUtil webClientUtil, EspnScoreboardClient espnScoreboardClient,
                           TeamRecordRepository teamRecordRepository) {
        this.gameRepository = gameRepository;
        this.gameDetailRepository = gameDetailRepository;
        this.gameDetailSyncJob = gameDetailSyncJob;
        this.webClientUtil = webClientUtil;
        this.espnScoreboardClient = espnScoreboardClient;
        this.teamRecordRepository = teamRecordRepository;
    }

    /**
     * 整赛季同步：作为赛程骨架来源使用（该端点位于数据源演示环境，比分字段为模拟值），
     * 真实比分需按日调用 syncGamesByDate 修正
     */
    @Override
    public Mono<ResultVO<Void>> syncGamesBySeason(SyncGamesBySeasonReq req) {
        int season = req.getSeason();
        return webClientUtil.get(nbaUrl + "Games/" + season + "NBA?key=" + nbaKey)
                .flatMap(result -> saveGames(parseGames(result), Map.of()));
    }

    /**
     * 按日同步比赛：赛程骨架取自 GamesByDate（对阵/球馆/频道等完整字段），
     * 比分用 ESPN 计分板的真实比分覆盖后入库（演示环境下 GamesByDate 的比分是模拟值，
     * 需以真实数据源校正；ESPN 免密钥无配额，原 ScoresBasic 按调用计配额已弃用）；
     * ESPN 拉取失败时降级为按赛程原始数据同步，不阻断赛程
     */
    @Override
    public Mono<ResultVO<Void>> syncGamesByDate(SyncGamesByDateReq req) {
        String date = req.getDate();
        return webClientUtil.get(nbaUrl + "GamesByDate/" + date + "?key=" + nbaKey)
                .flatMap(scheduleJson -> espnScoreboardClient.fetchGames(date)
                        .map(espnGames -> new MergedGames(mergeEspnScores(scheduleJson, espnGames),
                                espnGames.stream().collect(Collectors.toMap(
                                        EspnGame::matchKey, Function.identity(), (a, b) -> a)))))
                .flatMap(merged -> saveGames(merged.games(), merged.espnGames()));
    }

    private record MergedGames(List<Game> games, Map<String, EspnGame> espnGames) {
    }

    /**
     * 合并赛程与 ESPN 真实比分：对阵按「美东比赛日 + 主客队缩写」对齐（game_id 不同源无法直接关联），
     * 覆盖比分/状态/完场旗标（球馆/频道等赛程结构字段保持 GamesByDate 来源）
     */
    private List<Game> mergeEspnScores(String scheduleJson, List<EspnGame> espnGames) {
        List<Game> schedules = parseGames(scheduleJson);
        if (CollectionUtils.isEmpty(espnGames)) {
            return schedules;
        }
        Map<String, EspnGame> espnMap = espnGames.stream()
                .collect(Collectors.toMap(EspnGame::matchKey, Function.identity(), (first, second) -> first));
        for (Game schedule : schedules) {
            if (schedule.getDay() == null) {
                continue;
            }
            EspnGame real = espnMap.get(EspnScoreboardClient.matchKey(schedule.getDay().toLocalDate(),
                    schedule.getAwayTeam(), schedule.getHomeTeam()));
            if (real == null) {
                continue;
            }
            schedule.setAwayTeamScore(real.awayScore());
            schedule.setHomeTeamScore(real.homeScore());
            schedule.setStatus(real.status());
            schedule.setIsClosed(real.closed());
        }
        return schedules;
    }

    /**
     * 比赛列表 upsert：逐场按 game_id 更新或插入。
     * espnGames 中包含的比赛才允许更新比分/状态；赛程接口的模拟比分绝不覆盖库内真实数据。
     */
    private Mono<ResultVO<Void>> saveGames(List<Game> games, Map<String, EspnGame> espnGames) {
        if (CollectionUtils.isEmpty(games)) {
            return Mono.just(ResultVO.ok());
        }
        return Flux.fromIterable(games)
                .flatMap(game -> upsertGame(game, espnGames), 4)
                .then(Mono.just(ResultVO.ok()));
    }

    /**
     * 解析外部返回的 JSON 为 Game 列表并补齐审计字段（解析失败按空处理）
     */
    private List<Game> parseGames(String result) {
        log.info("games result length:{}", StringUtils.length(result));
        List<Game> parsed = Optional.ofNullable(result)
                .map(i -> JsonUtils.readList(i, Game.class))
                .orElse(List.of());
        if (parsed.isEmpty() && StringUtils.length(result) > 2) {
            log.warn("比赛数据解析为空，请检查字段映射: length={}", StringUtils.length(result));
        }
        return parsed.stream()
                .map(g -> {
                    Game game = new Game();
                    BeanUtils.copyProperties(g, game);
                    game.setCreateUser("system");
                    game.setUpdateUser("system");
                    return game;
                })
                .toList();
    }

    /**
     * 单场比赛 upsert：按 game_id 查有效记录，存在则显式 UPDATE（项目 R2DBC 实体无 @Id 注解，
     * save() 对存量记录会误走 INSERT，更新必须使用显式 UPDATE 语句），不存在则插入
     */
    private Mono<Void> upsertGame(Game game, Map<String, EspnGame> espnGames) {
        Integer gameId = game.getGameId();
        if (gameId == null || gameId == 0) {
            log.warn("比赛数据缺少 gameId，跳过同步: {}", game);
            return Mono.empty();
        }
        boolean remoteMatched = game.getDay() != null && espnGames.containsKey(
                EspnScoreboardClient.matchKey(game.getDay().toLocalDate(),
                        game.getAwayTeam(), game.getHomeTeam()));
        return gameRepository.findByGameId(gameId)
                .flatMap(existing -> {
                    if (!remoteMatched) {
                        // 赛程源比分是演示/模拟值，ESPN 未匹配时保留库内已有比分与状态
                        game.setAwayTeamScore(existing.getAwayTeamScore());
                        game.setHomeTeamScore(existing.getHomeTeamScore());
                        game.setStatus(existing.getStatus());
                        game.setIsClosed(existing.getIsClosed());
                        game.setUpdated(existing.getUpdated());
                    }
                    return gameRepository.updateGame(gameId,
                            defaultInt(game.getSeason()), defaultInt(game.getSeasonType()),
                            defaultString(game.getStatus()), game.getDay(), game.getDateTime(),
                            defaultString(game.getAwayTeam()), defaultString(game.getHomeTeam()),
                            defaultInt(game.getAwayTeamId()), defaultInt(game.getHomeTeamId()),
                            defaultInt(game.getStadiumId()), defaultString(game.getChannel()),
                            game.getAttendance(), game.getAwayTeamScore(), game.getHomeTeamScore(),
                            game.getUpdated(), Boolean.TRUE.equals(game.getIsClosed()),
                            game.getGameEndDateTime(), Boolean.TRUE.equals(game.getNeutralVenue()),
                            game.getDateTimeUtc(), Boolean.TRUE.equals(game.getInseasonTournament()),
                            defaultInt(game.getGlobalGameId()), "system")
                            .thenReturn(game);
                })
                .switchIfEmpty(Mono.defer(() -> {
                    if (!remoteMatched) {
                        game.setAwayTeamScore(null);
                        game.setHomeTeamScore(null);
                        game.setIsClosed(false);
                        if (StringUtils.isBlank(game.getStatus())) {
                            game.setStatus("Scheduled");
                        }
                    }
                    return gameRepository.save(game);
                }))
                .then()
                // 多实例/手动同步并发插入同一 game_id 时由 uk_game_id_active 兜底；
                // 本轮跳过即可，下一轮会走更新分支
                .onErrorResume(DuplicateKeyException.class, e -> {
                    log.warn("比赛并发插入冲突，跳过本轮: gameId={}", gameId);
                    return Mono.empty();
                });
    }

    @Override
    public Mono<ResultVO<GetGamesRes>> getGamePage(GetGamesReq req) {
        String timelineMode = StringUtils.defaultIfBlank(req.getTimelineMode(), "");
        if (StringUtils.isBlank(timelineMode)) {
            return getGamePaged(req);
        }
        if (!TIMELINE_FORWARD.equals(timelineMode) && !TIMELINE_BACKWARD.equals(timelineMode)) {
            return Mono.just(ResultVO.<GetGamesRes>fail("不支持的时间线模式: " + timelineMode));
        }
        return getGameTimeline(req, TIMELINE_FORWARD.equals(timelineMode));
    }

    private Mono<ResultVO<GetGamesRes>> getGamePaged(GetGamesReq req) {
        int currentPage = PageUtils.page(req.getCurrentPage());
        int pageSize = PageUtils.size(req.getPageSize());
        long offset = PageUtils.offset(currentPage, pageSize);
        int season = req.getSeason();
        int teamId = req.getTeamId();
        String date = StringUtils.defaultIfBlank(req.getDate(), "");
        return gameRepository.countByFilter(teamId, season, date)
                .flatMap(total -> {
                    if (total == 0) {
                        return Mono.just(ResultVO.ok(GetGamesRes.newBuilder().getDefaultInstanceForType()));
                    }
                    return gameRepository.pageByFilter(teamId, season, date, pageSize, offset)
                            .collectList()
                            .flatMap(this::toGameInfosWithTops)
                            .map(list -> GetGamesRes.newBuilder()
                                    .setTotal(total)
                                    .addAllGames(list)
                                    .build())
                            .map(ResultVO::ok);
                });
    }

    /**
     * 赛程时间线：以锚点日（中国观赛日）为起点、游标 (cursorDay, cursorId) 行级翻页。
     * forward 取锚点日及以后按比赛日正序，backward 取锚点日以前按倒序（反转为正序返回）
     */
    private Mono<ResultVO<GetGamesRes>> getGameTimeline(GetGamesReq req, boolean forward) {
        int teamId = req.getTeamId();
        int season = req.getSeason();
        int limit = req.getPageSize() > 0
                ? Math.min(req.getPageSize(), PageUtils.MAX_PAGE_SIZE)
                : DEFAULT_TIMELINE_LIMIT;
        String anchorDay = StringUtils.defaultIfBlank(req.getAnchorDay(),
                LocalDate.now(CHINA_ZONE).format(DATE_FORMATTER));
        String cursorDay = StringUtils.defaultIfBlank(req.getCursorDay(), "");
        long cursorId = req.getCursorId();
        Flux<Game> query = forward
                ? gameRepository.timelineForward(teamId, season, anchorDay, cursorDay, cursorId, limit)
                : gameRepository.timelineBackward(teamId, season, anchorDay, cursorDay, cursorId, limit);
        return query.collectList()
                .flatMap(this::toGameInfosWithTops)
                .map(list -> {
                    List<GameInfo> ordered = new ArrayList<>(list);
                    if (!forward) {
                        Collections.reverse(ordered);
                    }
                    return ResultVO.ok(GetGamesRes.newBuilder()
                            .setTotal(ordered.size())
                            .addAllGames(ordered)
                            .build());
                });
    }

    @Override
    public Mono<ResultVO<GetGamesRes>> getRecentGames() {
        return gameRepository.findUpcoming(RECENT_LIMIT)
                .collectList()
                .flatMap(this::toGameInfosWithTops)
                .map(list -> ResultVO.ok(GetGamesRes.newBuilder()
                        .setTotal(list.size())
                        .addAllGames(list)
                        .build()));
    }

    @Override
    public Mono<ResultVO<GetGameCalendarRes>> getGameCalendar(GetGameCalendarReq req) {
        int season = req.getSeason();
        int teamId = req.getTeamId();
        String month = StringUtils.defaultIfBlank(req.getMonth(), "");
        return gameRepository.findByMonth(month, season, teamId)
                .map(g -> formatChinaDay(g.getDay()))
                .filter(StringUtils::isNotBlank)
                .collectMultimap(day -> day)
                .map(dayMap -> {
                    GetGameCalendarRes.Builder builder = GetGameCalendarRes.newBuilder();
                    dayMap.forEach((day, days) -> builder.addDays(GameDayCount.newBuilder()
                            .setDay(day)
                            .setCount(days.size())
                            .build()));
                    return ResultVO.ok(builder.build());
                });
    }

    /**
     * 比赛详情：基础信息与每节比分/球员数据全部读库（详情由 syncGameDetailTask 定时同步入库），
     * 不再实时请求外部数据源；详情尚未同步时仅返回基础信息
     */
    @Override
    public Mono<ResultVO<GetGameDetailRes>> getGameDetail(GetGameDetailReq req) {
        int gameId = req.getGameId();
        return gameRepository.findByGameId(gameId)
                .flatMap(game -> gameDetailRepository.findByGameId(gameId)
                        .map(detail -> GameDetailCodec.toProto(toGameInfo(game, detail), detail.getDetailJson()))
                        .defaultIfEmpty(GameDetail.newBuilder().setGame(toGameInfo(game)).build()))
                .map(detail -> ResultVO.ok(GetGameDetailRes.newBuilder().setDetail(detail).build()))
                .switchIfEmpty(Mono.just(ResultVO.<GetGameDetailRes>fail("比赛不存在: " + gameId)));
    }

    /**
     * 按比赛日回填详情（美东日期）：运维手动补齐历史比赛详情用
     */
    @Override
    public Mono<ResultVO<Void>> syncGameDetailByDate(SyncGamesByDateReq req) {
        LocalDate day;
        try {
            day = LocalDate.parse(req.getDate());
        } catch (DateTimeParseException e) {
            return Mono.just(ResultVO.fail("日期格式应为 yyyy-MM-dd"));
        }
        return gameDetailSyncJob.syncDates(List.of(day)).map(count -> ResultVO.<Void>ok());
    }

    /**
     * 实体转 proto 消息（比赛日 / 开赛时间 / 完场时间转中国观赛口径：日期 + 1 天、时间转北京时间；空值用默认值替换）
     */
    /**
     * 批量附加两队最佳球员：仅对已有比分/已结束的比赛查询详情，避免为未开赛比赛做无谓查询
     */
    private Mono<List<GameInfo>> toGameInfosWithTops(List<Game> games) {
        List<Integer> gameIds = games.stream()
                .filter(this::hasScoreData)
                .map(Game::getGameId)
                .filter(Objects::nonNull)
                .distinct()
                .limit(50)
                .toList();
        Mono<Map<Integer, GameDetailEntity>> detailMono = gameIds.isEmpty()
                ? Mono.just(Map.<Integer, GameDetailEntity>of())
                : gameDetailRepository.findByGameIdIn(gameIds).collectMap(GameDetailEntity::getGameId);
        return Mono.zip(detailMono, loadTeamRecords(games))
                .map(tuple -> {
                    Map<Integer, GameDetailEntity> details = tuple.getT1();
                    Map<String, TeamRecordRepository.TeamRecord> records = tuple.getT2();
                    return games.stream()
                            .map(game -> withRecord(toGameInfo(game, details.get(game.getGameId())), game, records))
                            .toList();
                });
    }

    /** 按赛季批量加载球队战绩（同页通常只涉及一个赛季） */
    private Mono<Map<String, TeamRecordRepository.TeamRecord>> loadTeamRecords(List<Game> games) {
        List<Integer> seasons = games.stream()
                .map(Game::getSeason)
                .filter(Objects::nonNull)
                .filter(season -> season > 0)
                .distinct()
                .toList();
        if (seasons.isEmpty()) {
            return Mono.just(Map.of());
        }
        return Flux.fromIterable(seasons)
                .flatMap(season -> teamRecordRepository.findBySeason(season)
                        .map(record -> Map.entry(recordKey(season, record.teamKey()), record)))
                .collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    private String recordKey(int season, String team) {
        return season + "|" + StringUtils.defaultString(team);
    }

    private GameInfo withRecord(GameInfo info, Game game,
                                Map<String, TeamRecordRepository.TeamRecord> records) {
        int season = defaultInt(game.getSeason());
        TeamRecordRepository.TeamRecord away = records.get(recordKey(season, game.getAwayTeam()));
        TeamRecordRepository.TeamRecord home = records.get(recordKey(season, game.getHomeTeam()));
        if (away == null && home == null) {
            return info;
        }
        GameInfo.Builder builder = info.toBuilder();
        if (away != null) {
            builder.setAwayRecord(toRecordInfo(away));
        }
        if (home != null) {
            builder.setHomeRecord(toRecordInfo(home));
        }
        return builder.build();
    }

    private TeamRecordInfo toRecordInfo(TeamRecordRepository.TeamRecord record) {
        return TeamRecordInfo.newBuilder()
                .setTeamKey(StringUtils.defaultString(record.teamKey()))
                .setWins(record.wins())
                .setLosses(record.losses())
                .setHomeWins(record.homeWins())
                .setHomeLosses(record.homeLosses())
                .setAwayWins(record.awayWins())
                .setAwayLosses(record.awayLosses())
                .build();
    }

    private boolean hasScoreData(Game game) {
        String status = StringUtils.defaultString(game.getStatus());
        return STATUS_IN_PROGRESS.equals(status) || STATUS_FINAL.equals(status)
                || Boolean.TRUE.equals(game.getIsClosed());
    }

    private GameInfo toGameInfo(Game game, GameDetailEntity detail) {
        GameInfo.Builder builder = toGameInfo(game).toBuilder();
        if (detail == null) {
            return builder.build();
        }
        GameDetailCodec.TopPlayers tops = GameDetailCodec.topPlayers(detail.getDetailJson());
        if (tops.away() != null) {
            builder.setAwayTop(tops.away());
        }
        if (tops.home() != null) {
            builder.setHomeTop(tops.home());
        }
        builder.addAllPeriods(GameDetailCodec.periods(detail.getDetailJson()));
        HighlightVideo highlight = GameDetailCodec.topHighlight(detail.getDetailJson());
        if (highlight != null) {
            builder.setHighlight(highlight);
        }
        return builder.build();
    }

    private GameInfo toGameInfo(Game g) {
        return GameInfo.newBuilder()
                .setGameId(defaultInt(g.getGameId()))
                .setId(defaultLong(g.getId()))
                .setSeason(defaultInt(g.getSeason()))
                .setSeasonType(defaultInt(g.getSeasonType()))
                .setStatus(defaultString(g.getStatus()))
                .setPeriod(defaultInt(g.getPeriod()))
                .setClock(defaultString(g.getClock()))
                .setStatusDetail(defaultString(g.getStatusDetail()))
                .setDay(formatChinaDay(g.getDay()))
                .setDateTime(formatChinaDateTime(g.getDateTime()))
                .setAwayTeam(defaultString(g.getAwayTeam()))
                .setHomeTeam(defaultString(g.getHomeTeam()))
                .setAwayTeamId(defaultInt(g.getAwayTeamId()))
                .setHomeTeamId(defaultInt(g.getHomeTeamId()))
                .setStadiumId(defaultInt(g.getStadiumId()))
                .setChannel(defaultString(g.getChannel()))
                .setAttendance(defaultInt(g.getAttendance()))
                .setAwayTeamScore(defaultInt(g.getAwayTeamScore()))
                .setHomeTeamScore(defaultInt(g.getHomeTeamScore()))
                .setUpdated(formatDateTime(g.getUpdated()))
                .setIsClosed(Boolean.TRUE.equals(g.getIsClosed()))
                .setGameEndDateTime(formatChinaDateTime(g.getGameEndDateTime()))
                .setNeutralVenue(Boolean.TRUE.equals(g.getNeutralVenue()))
                .setDateTimeUtc(formatDateTime(g.getDateTimeUtc()))
                .setInseasonTournament(Boolean.TRUE.equals(g.getInseasonTournament()))
                .setGlobalGameId(defaultInt(g.getGlobalGameId()))
                .build();
    }

    /**
     * 比赛日转中国观赛日期（美东比赛日 + 1 天：NBA 比赛北京时间均在美东次日凌晨至中午开赛）
     */
    private static String formatChinaDay(LocalDateTime gameDay) {
        if (gameDay == null) {
            return "";
        }
        return gameDay.plusDays(1).format(DATE_FORMATTER);
    }

    /**
     * 美东时间转北京时间（夏令时/冬令时自动处理，如美东 20:30 = 北京时间次日 08:30）
     */
    private static String formatChinaDateTime(LocalDateTime gameTime) {
        if (gameTime == null) {
            return "";
        }
        return gameTime.atZone(GAME_ZONE).withZoneSameInstant(CHINA_ZONE).toLocalDateTime().format(DATE_TIME_FORMATTER);
    }
}
