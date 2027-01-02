package com.rivers.moment.service.impl;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 社交变更 SSE 广播：关注/取关后通过 Redis Pub/Sub 跨实例分发，向在线用户推送 social_changed 事件
 */
@Slf4j
@Service
public class SocialSseService {

    public static final String SOCIAL_CHANGED_CHANNEL = "moment:social:changed";

    private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(20);

    private final Map<String, Set<Sinks.Many<ServerSentEvent<SocialChangeEvent>>>> subscribers =
            new ConcurrentHashMap<>();

    private final ReactiveStringRedisTemplate redisTemplate;

    public SocialSseService(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @PostConstruct
    public void initBroadcastSubscription() {
        redisTemplate.listenToChannel(SOCIAL_CHANGED_CHANNEL)
                .doOnSubscribe(_ -> log.info("社交变更广播订阅已启动: channel={}", SOCIAL_CHANGED_CHANNEL))
                .doOnNext(message -> pushLocal(message.getMessage()))
                .doOnError(e -> log.error("社交变更广播订阅异常，稍后重试: channel={}, err={}",
                        SOCIAL_CHANGED_CHANNEL, e.getMessage()))
                .retryWhen(Retry.backoff(Long.MAX_VALUE, Duration.ofSeconds(5)))
                .subscribe(_ -> {
                }, e -> log.error("社交变更广播订阅终止: channel={}, err={}",
                        SOCIAL_CHANGED_CHANNEL, e.getMessage()));
    }

    public Flux<ServerSentEvent<SocialChangeEvent>> subscribe(String userId) {
        Sinks.Many<ServerSentEvent<SocialChangeEvent>> sink =
                Sinks.many().multicast().onBackpressureBuffer(64, false);
        subscribers.computeIfAbsent(userId, key -> ConcurrentHashMap.newKeySet()).add(sink);
        Flux<ServerSentEvent<SocialChangeEvent>> heartbeat = Flux
                .interval(Duration.ZERO, HEARTBEAT_INTERVAL)
                .map(tick -> ServerSentEvent.<SocialChangeEvent>builder().comment("ping").build());
        return Flux.merge(sink.asFlux(), heartbeat)
                .doFinally(signal -> removeSubscriber(userId, sink));
    }

    /**
     * 发布社交变更事件到 Redis 广播频道，所有 moment-server 实例订阅后推送各自本地的 SSE 连接
     */
    public void notifyUser(String userId) {
        if (StringUtils.isBlank(userId)) {
            return;
        }
        redisTemplate.convertAndSend(SOCIAL_CHANGED_CHANNEL, userId)
                .subscribe(receivers -> log.debug("社交变更事件已发布: userId={}, 频道订阅数={}", userId, receivers),
                        e -> log.error("社交变更事件发布失败: userId={}, err={}", userId, e.getMessage()));
    }

    private void pushLocal(String userId) {
        Set<Sinks.Many<ServerSentEvent<SocialChangeEvent>>> userSinks = subscribers.get(userId);
        if (userSinks == null || userSinks.isEmpty()) {
            return;
        }
        ServerSentEvent<SocialChangeEvent> event = ServerSentEvent
                .builder(new SocialChangeEvent("social_changed"))
                .build();
        for (Sinks.Many<ServerSentEvent<SocialChangeEvent>> sink : userSinks) {
            sink.tryEmitNext(event);
        }
    }

    private void removeSubscriber(String userId,
                                  Sinks.Many<ServerSentEvent<SocialChangeEvent>> sink) {
        Set<Sinks.Many<ServerSentEvent<SocialChangeEvent>>> userSinks = subscribers.get(userId);
        if (userSinks == null) {
            return;
        }
        userSinks.remove(sink);
        if (userSinks.isEmpty()) {
            subscribers.remove(userId, userSinks);
        }
    }

    public record SocialChangeEvent(String action) {
    }
}
