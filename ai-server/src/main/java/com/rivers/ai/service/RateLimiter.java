package com.rivers.ai.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 固定窗口限流：分钟级 + 每日级。Redis 不可用时放行（fail-open），不阻断问答。
 */
@Component
public class RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

    private final ReactiveStringRedisTemplate redis;

    @Value("${ai.rate.per-minute:10}")
    private int perMinute;

    @Value("${ai.rate.per-day:200}")
    private int perDay;

    public RateLimiter(ReactiveStringRedisTemplate redis) {
        this.redis = redis;
    }

    public Mono<Boolean> tryAcquire(String userId) {
        long minute = System.currentTimeMillis() / 60_000;
        String minuteKey = "ai:rate:m:" + userId + ":" + minute;
        String dayKey = "ai:rate:d:" + userId + ":" + LocalDate.now(ZoneId.of("Asia/Shanghai"));
        return Mono.zip(incr(minuteKey, Duration.ofSeconds(120)), incr(dayKey, Duration.ofHours(26)))
                .map(tuple -> tuple.getT1() <= perMinute && tuple.getT2() <= perDay)
                .onErrorResume(e -> {
                    log.warn("AI 限流检查失败，放行: userId={}, error={}", userId, e.toString());
                    return Mono.just(true);
                });
    }

    private Mono<Long> incr(String key, Duration ttl) {
        return redis.opsForValue().increment(key)
                .flatMap(value -> value != null && value == 1L
                        ? redis.expire(key, ttl).thenReturn(value)
                        : Mono.just(value == null ? 0L : value));
    }
}