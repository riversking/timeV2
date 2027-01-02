package com.rivers.nba.job;

import com.rivers.nba.client.EspnScoreboardClient;
import com.rivers.nba.client.EspnScoreboardClient.EspnGameDetail;
import com.rivers.nba.entity.Game;
import com.rivers.nba.entity.GameDetailEntity;
import com.rivers.nba.repository.GameDetailRepository;
import com.rivers.nba.repository.GameRepository;
import com.rivers.nba.utils.GameDetailCodec;
import com.rivers.nba.service.impl.ScorePushServiceImpl;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * <p>
 * 比赛详情同步：定时从 ESPN 拉取每节比分与球员数据表落库（含完场最终数据），
 * 门户详情页只读库，彻底去掉按用户实时请求外部数据源的 2~9 秒等待；
 * 详情有变化时通过 SSE 广播给前端直接渲染
 * </p>
 *
 * @author rivers
 * @since 2026-11-06
 */
@Slf4j
@Component
public class GameDetailSyncJob {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private static final ZoneId GAME_ZONE = ZoneId.of("America/New_York");

    private static final String STATUS_IN_PROGRESS = "InProgress";

    private static final String STATUS_FINAL = "Final";

    private static final Set<String> NOT_SYNCED_STATUSES = Set.of("Postponed", "Canceled");

    private static final int SYNC_CONCURRENCY = 4;

    private final GameRepository gameRepository;

    private final GameDetailRepository gameDetailRepository;

    private final EspnScoreboardClient espnScoreboardClient;

    private final ScorePushServiceImpl scorePushService;

    public GameDetailSyncJob(GameRepository gameRepository, GameDetailRepository gameDetailRepository,
                             EspnScoreboardClient espnScoreboardClient, ScorePushServiceImpl scorePushService) {
        this.gameRepository = gameRepository;
        this.gameDetailRepository = gameDetailRepository;
        this.espnScoreboardClient = espnScoreboardClient;
        this.scorePushService = scorePushService;
    }

    /**
     * 同步今日/昨日（美东比赛日）比赛详情：由 timer-batch 的 syncGameDetailTask 定时触发
     */
    @SchedulerLock(name = "nbaGameDetailSyncJob", lockAtMostFor = "5m")
    public void syncActiveDays() {
        LocalDate usToday = LocalDate.now(GAME_ZONE);
        try {
            Integer updated = syncDates(List.of(usToday.minusDays(1), usToday)).block(Duration.ofMinutes(3));
            log.info("比赛详情定时同步结束: 更新条数={}", updated);
        } catch (Exception e) {
            log.error("比赛详情定时同步异常: {}", e.getMessage());
        }
    }

    /**
     * 同步指定比赛日（美东日期）的详情，返回实际更新条数；按日一次计分板 + 逐场概要并发拉取
     */
    public Mono<Integer> syncDates(List<LocalDate> days) {
        return Flux.fromIterable(days)
                .distinct()
                .concatMap(this::syncDay)
                .reduce(0, Integer::sum);
    }

    private Mono<Integer> syncDay(LocalDate day) {
        String date = day.format(DATE_FORMATTER);
        return gameRepository.findByDay(date)
                .collectList()
                .flatMap(games -> {
                    if (games.isEmpty()) {
                        return Mono.just(0);
                    }
                    return loadExisting(games)
                            .flatMap(existing -> syncDayDetails(date, games, existing));
                })
                .doOnNext(count -> log.info("比赛详情同步完成: date={}, 更新={}", date, count))
                .onErrorResume(e -> {
                    log.error("比赛详情同步失败: date={}, err={}", date, e.getMessage());
                    return Mono.just(0);
                });
    }

    private Mono<Map<Integer, GameDetailEntity>> loadExisting(List<Game> games) {
        return Flux.fromIterable(games)
                .flatMap(game -> gameDetailRepository.findByGameId(game.getGameId())
                        .map(detail -> Map.entry(game.getGameId(), detail)), SYNC_CONCURRENCY)
                .collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    private Mono<Integer> syncDayDetails(String date, List<Game> games, Map<Integer, GameDetailEntity> existing) {
        Map<String, Game> candidates = games.stream()
                .filter(game -> game.getDay() != null)
                .filter(game -> isCandidate(game, existing.get(game.getGameId())))
                .collect(Collectors.toMap(this::matchKey, Function.identity(), (a, b) -> a));
        if (candidates.isEmpty()) {
            return Mono.just(0);
        }
        return espnScoreboardClient.fetchDetailsFor(date, candidates.keySet())
                .flatMapMany(Flux::fromIterable)
                .concatMap(detail -> saveIfChanged(candidates.get(detail.game().matchKey()), detail, existing))
                .reduce(0, Integer::sum);
    }

    /**
     * 是否需要拉取详情：未开赛不拉；进行中/待收尾持续刷新；完场首次抓取成功即标记最终，不再重复拉取。
     * 已从数据源移除的延期/取消比赛不再请求；历史回填仍可通过 closed 分支补齐最终数据。
     */
    private boolean isCandidate(Game game, GameDetailEntity existing) {
        String status = StringUtils.defaultString(game.getStatus());
        boolean closed = Boolean.TRUE.equals(game.getIsClosed());
        boolean inProgress = STATUS_IN_PROGRESS.equals(status);
        boolean finalStatus = STATUS_FINAL.equals(status);
        if (!closed && NOT_SYNCED_STATUSES.contains(status)) {
            return false;
        }
        if (existing == null) {
            return closed || inProgress || finalStatus;
        }
        if (closed) {
            return !Integer.valueOf(1).equals(existing.getIsFinal());
        }
        return inProgress || finalStatus;
    }

    private String matchKey(Game game) {
        return EspnScoreboardClient.matchKey(game.getDay().toLocalDate(), game.getAwayTeam(), game.getHomeTeam());
    }

    private Mono<Integer> saveIfChanged(Game game, EspnGameDetail detail,
                                          Map<Integer, GameDetailEntity> existing) {
        GameDetailEntity current = existing.get(game.getGameId());
        String nextJson = GameDetailCodec.toJson(detail, game.getAwayTeam(), game.getHomeTeam());
        // 概要接口失败/只返回单侧数据时保留库内已有球员数据，只用最新节比分覆盖
        String json = current != null && detail.boxes().size() < 2
                ? GameDetailCodec.preserveBoxes(nextJson, current.getDetailJson())
                : nextJson;
        // 完场且已拿到球员数据才标记最终，概要拉取失败时留 0 等下一轮重试
        boolean isFinal = Boolean.TRUE.equals(game.getIsClosed()) && !detail.boxes().isEmpty();
        if (current != null && json.equals(current.getDetailJson())
                && isFinal == Integer.valueOf(1).equals(current.getIsFinal())) {
            return Mono.just(0);
        }
        return gameDetailRepository.upsert(game.getGameId(), json, isFinal)
                .doOnNext(rows -> {
                    scorePushService.broadcastGameDetail(game.getGameId());
                    log.info("比赛详情已入库并推送: gameId={}, final={}", game.getGameId(), isFinal);
                })
                .thenReturn(1);
    }
}