package com.rivers.nba.service.impl;

import com.rivers.core.util.JsonUtils;
import com.rivers.nba.entity.Game;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;
import reactor.util.retry.Retry;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import static com.rivers.core.util.DateTimeUtils.formatDate;
import static com.rivers.core.util.DateTimeUtils.formatDateTime;
import static com.rivers.core.util.ValueUtils.defaultInt;
import static com.rivers.core.util.ValueUtils.defaultString;

/**
 * <p>
 * 比分实时推送服务（SSE 广播：后台发现比分变动后主动推送前台，前台无需轮询）
 * </p>
 *
 * @author rivers
 * @since 2026-10-08
 */
@Slf4j
@Service
public class ScorePushServiceImpl {

    /**
     * 比分变动事件名（前台按此事件名监听）
     */
    public static final String EVENT_SCORE_UPDATE = "scoreUpdate";

    /**
     * 比赛详情变动事件名（每节比分 / 球员数据同步入库后推送，前台按事件内 gameId 匹配）
     */
    public static final String EVENT_GAME_DETAIL_UPDATE = "gameDetailUpdate";

    /**
     * 比分变动广播频道（多实例部署：任一变更来源发布到该频道，所有实例订阅后推送各自本地 SSE 客户端）
     */
    public static final String BROADCAST_CHANNEL = "nba:score:update";

    /**
     * 比赛详情变动广播频道
     */
    public static final String DETAIL_BROADCAST_CHANNEL = "nba:game:detail:update";

    private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(30);

    /**
     * 当前在线的比分推送订阅者（每个 SSE 连接一个独立 emitter，断开自动移除，避免共享 Sink 状态残留导致后续订阅收不到事件）
     */
    private final Map<Long, FluxSink<ServerSentEvent<String>>> subscribers = new ConcurrentHashMap<>();

    private final AtomicLong subscriberSeq = new AtomicLong();

    private final ReactiveStringRedisTemplate redisTemplate;

    public ScorePushServiceImpl(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 启动时订阅广播频道：收到任意实例发布的比分/详情变动后，推送本实例的 SSE 订阅者
     */
    @PostConstruct
    public void initBroadcastSubscription() {
        subscribeChannel(BROADCAST_CHANNEL, this::pushScore);
        subscribeChannel(DETAIL_BROADCAST_CHANNEL, this::pushDetail);
    }

    private void subscribeChannel(String channel, Consumer<String> consumer) {
        redisTemplate.listenToChannel(channel)
                .doOnSubscribe(_ -> log.info("广播订阅已启动: channel={}", channel))
                .doOnNext(message -> consumer.accept(message.getMessage()))
                .doOnError(e -> log.error("广播订阅异常，稍后重试: channel={}, err={}", channel, e.getMessage()))
                .retryWhen(Retry.backoff(Long.MAX_VALUE, Duration.ofSeconds(5)))
                .subscribe(_ -> {
                }, e -> log.error("广播订阅终止: channel={}, err={}", channel, e.getMessage()));
    }

    /**
     * 前台订阅的比分事件流（每连接独立 emitter + 30 秒心跳保活，防止网关/代理空闲断流）
     * <p>
     * 心跳首拍立即发出：SSE 只有在首次写入时才提交响应头，若等 30 秒才首拍，
     * 客户端在建立阶段收不到 200，会按响应超时（约 30 秒）直接断开连接。
     */
    public Flux<ServerSentEvent<String>> stream() {
        Flux<ServerSentEvent<String>> heartbeat = Flux.interval(Duration.ZERO, HEARTBEAT_INTERVAL)
                .map(_ -> ServerSentEvent.<String>builder().comment("ping").build());
        return Flux.merge(events(), heartbeat);
    }

    /**
     * 构造向当前订阅者广播的事件源（订阅时登记，取消或释放时移除）
     */
    private Flux<ServerSentEvent<String>> events() {
        return Flux.create(emitter -> {
            long subscriberId = subscriberSeq.incrementAndGet();
            subscribers.put(subscriberId, emitter);
            log.info("比分推送订阅者加入: id={}, 在线数={}", subscriberId, subscribers.size());
            emitter.onDispose(() -> {
                subscribers.remove(subscriberId);
                log.info("比分推送订阅者退出: id={}, 在线数={}", subscriberId, subscribers.size());
            });
        }, FluxSink.OverflowStrategy.LATEST);
    }

    /**
     * 发布比分变动到广播频道（多实例部署：所有实例订阅后各自推送本地 SSE 客户端，保证每个客户端恰好收到一份）
     */
    public void broadcastScoreChange(Game game) {
        String data = buildScoreJson(game);
        redisTemplate.convertAndSend(BROADCAST_CHANNEL, data)
                .doOnNext(receivers -> log.info("比分变动已发布到广播频道: 频道订阅数={}, data={}", receivers, data))
                .doOnError(e -> log.error("比分变动发布失败: gameId={}, err={}", game.getGameId(), e.getMessage()))
                .subscribe();
    }

    /**
     * 推送比分事件给本地 SSE 订阅者（无订阅者时静默丢弃，慢订阅者按最新值覆盖）
     */
    private void pushScore(String data) {
        pushEvent(EVENT_SCORE_UPDATE, data);
    }

    /**
     * 推送比赛详情事件给本地 SSE 订阅者
     */
    private void pushDetail(String data) {
        pushEvent(EVENT_GAME_DETAIL_UPDATE, data);
    }

    private void pushEvent(String eventName, String data) {
        ServerSentEvent<String> event = ServerSentEvent.<String>builder()
                .event(eventName)
                .data(data)
                .build();
        int pushed = 0;
        for (Map.Entry<Long, FluxSink<ServerSentEvent<String>>> entry : subscribers.entrySet()) {
            FluxSink<ServerSentEvent<String>> subscriber = entry.getValue();
            if (subscriber.isCancelled()) {
                subscribers.remove(entry.getKey());
                continue;
            }
            try {
                subscriber.next(event);
                pushed++;
            } catch (Exception e) {
                log.warn("推送事件失败, 移除订阅者: id={}, event={}", entry.getKey(), eventName);
                subscribers.remove(entry.getKey());
            }
        }
        log.info("事件已广播本地订阅者: event={}, 在线订阅={}", eventName, pushed);
    }

    /**
     * 发布比赛详情变动到广播频道：只发 gameId 失效通知，避免把整份详情（含投篮点）广播给所有连接
     */
    public void broadcastGameDetail(int gameId) {
        ObjectNode message = JsonUtils.newObject();
        message.put("gameId", gameId);
        message.put("updatedAt", formatDateTime(LocalDateTime.now()));
        String data = JsonUtils.toJson(message);
        redisTemplate.convertAndSend(DETAIL_BROADCAST_CHANNEL, data)
                .doOnNext(receivers -> log.info("比赛详情变动已发布: gameId={}, 频道订阅数={}", gameId, receivers))
                .doOnError(e -> log.error("比赛详情变动发布失败: gameId={}, err={}", gameId, e.getMessage()))
                .subscribe();
    }

    /**
     * 构造比分事件 JSON（字段名与列表接口 camelCase 保持一致）
     */
    private String buildScoreJson(Game game) {
        ObjectNode json = JsonUtils.newObject();
        json.put("gameId", defaultInt(game.getGameId()));
        json.put("day", formatDate(game.getDay()));
        json.put("dateTime", formatDateTime(game.getDateTime()));
        json.put("awayTeam", defaultString(game.getAwayTeam()));
        json.put("homeTeam", defaultString(game.getHomeTeam()));
        json.put("awayTeamScore", defaultInt(game.getAwayTeamScore()));
        json.put("homeTeamScore", defaultInt(game.getHomeTeamScore()));
        json.put("status", defaultString(game.getStatus()));
        json.put("period", defaultInt(game.getPeriod()));
        json.put("clock", defaultString(game.getClock()));
        json.put("statusDetail", defaultString(game.getStatusDetail()));
        json.put("isClosed", Boolean.TRUE.equals(game.getIsClosed()));
        return JsonUtils.toJson(json);
    }
}
