package com.rivers.user.service.impl;

import com.rivers.core.vo.ResultVO;
import com.rivers.proto.PortalCaptchaRes;
import com.rivers.user.utils.ImageCaptcha;
import com.rivers.user.utils.SliderCaptcha;
import com.rivers.user.vo.SliderCaptchaVO;
import com.rivers.user.vo.SliderVerifyReq;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.UUID;

/**
 * 门户验证码：图片验证码、滑块验证码、一次性票据与基于 Redis 的限流计数。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class PortalCaptchaService {

    private static final String CAPTCHA_PREFIX = "portal:captcha:";
    private static final String CAPTCHA_IP_PREFIX = "portal:captcha:ip:";
    private static final String SLIDER_PREFIX = "portal:slider:";
    private static final String SLIDER_TICKET_PREFIX = "portal:slider:ticket:";
    private static final Duration SLIDER_TTL = Duration.ofMinutes(2);
    private static final long SLIDER_MIN_DURATION_MS = 250L;
    private static final long CAPTCHA_IP_LIMIT = 30L;
    private static final Duration CAPTCHA_TTL = Duration.ofMinutes(2);
    private static final String TOO_MANY_REQUESTS = "请求过于频繁，请稍后再试";

    private final ReactiveStringRedisTemplate reactiveRedisTemplate;

    public Mono<ResultVO<PortalCaptchaRes>> generateCaptcha(String clientIp) {
        String ip = normalizeIp(clientIp);
        return checkLimit(CAPTCHA_IP_PREFIX + ip, CAPTCHA_IP_LIMIT, Duration.ofHours(1))
                .flatMap(allowed -> {
                    if (!Boolean.TRUE.equals(allowed)) {
                        return Mono.just(ResultVO.<PortalCaptchaRes>fail(TOO_MANY_REQUESTS));
                    }
                    return Mono.fromCallable(ImageCaptcha::generate)
                            .subscribeOn(Schedulers.boundedElastic())
                            .flatMap(captcha -> {
                                String captchaId = UUID.randomUUID().toString();
                                return reactiveRedisTemplate.opsForValue()
                                        .set(CAPTCHA_PREFIX + captchaId,
                                                captcha.code().toLowerCase(), CAPTCHA_TTL)
                                        .map(ok -> ResultVO.ok(PortalCaptchaRes.newBuilder()
                                                .setCaptchaId(captchaId)
                                                .setImageBase64(captcha.imageBase64())
                                                .build()));
                            });
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("生成图片验证码失败", e);
                    return Mono.just(ResultVO.fail("验证码生成失败"));
                });
    }

    /**
     * 验证码一次性消费：GETDEL 后比对（忽略大小写），过期/已用/不匹配均返回 false
     */
    public Mono<Boolean> verifyCaptcha(String captchaId, String captchaCode) {
        if (StringUtils.isBlank(captchaId) || StringUtils.isBlank(captchaCode)) {
            return Mono.just(false);
        }
        return reactiveRedisTemplate.opsForValue().getAndDelete(CAPTCHA_PREFIX + captchaId)
                .map(stored -> stored.equalsIgnoreCase(captchaCode.trim()))
                .defaultIfEmpty(false);
    }

    public Mono<ResultVO<SliderCaptchaVO>> generateSliderCaptcha(String clientIp) {
        String ip = normalizeIp(clientIp);
        return checkLimit(CAPTCHA_IP_PREFIX + ip, CAPTCHA_IP_LIMIT, Duration.ofHours(1))
                .flatMap(allowed -> {
                    if (!Boolean.TRUE.equals(allowed)) {
                        return Mono.just(ResultVO.<SliderCaptchaVO>fail(TOO_MANY_REQUESTS));
                    }
                    return Mono.fromCallable(SliderCaptcha::generate)
                            .subscribeOn(Schedulers.boundedElastic())
                            .flatMap(captcha -> {
                                String captchaId = UUID.randomUUID().toString();
                                String answer = captcha.targetX() + ":" + System.currentTimeMillis();
                                return reactiveRedisTemplate.opsForValue()
                                        .set(SLIDER_PREFIX + captchaId, answer, SLIDER_TTL)
                                        .map(ok -> ResultVO.ok(new SliderCaptchaVO(captchaId,
                                                captcha.backgroundBase64(), captcha.pieceBase64(),
                                                captcha.targetY(), SliderCaptcha.WIDTH,
                                                SliderCaptcha.HEIGHT, SliderCaptcha.PIECE_SIZE)));
                            });
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("生成滑块验证码失败", e);
                    return Mono.just(ResultVO.<SliderCaptchaVO>fail("验证码生成失败"));
                });
    }

    public Mono<ResultVO<String>> verifySliderCaptcha(SliderVerifyReq req, String clientIp) {
        if (req == null || StringUtils.isBlank(req.captchaId())
                || req.x() < 0 || req.x() > SliderCaptcha.WIDTH - SliderCaptcha.PIECE_SIZE) {
            return Mono.just(ResultVO.<String>fail("请拖动滑块完成验证"));
        }
        return reactiveRedisTemplate.opsForValue().getAndDelete(SLIDER_PREFIX + req.captchaId())
                .flatMap(answer -> {
                    if (!matchSlider(answer, req.x())) {
                        return Mono.just(ResultVO.<String>fail("验证失败，请重试"));
                    }
                    String ticket = UUID.randomUUID().toString();
                    return reactiveRedisTemplate.opsForValue()
                            .set(SLIDER_TICKET_PREFIX + ticket, normalizeIp(clientIp), SLIDER_TTL)
                            .map(ok -> ResultVO.<String>ok(ticket));
                })
                .defaultIfEmpty(ResultVO.<String>fail("验证已过期，请重试"))
                .onErrorResume(Exception.class, e -> {
                    log.error("滑块验证失败: captchaId={}", req.captchaId(), e);
                    return Mono.just(ResultVO.<String>fail("验证失败，请重试"));
                });
    }

    private boolean matchSlider(String answer, int x) {
        String[] parts = answer.split(":");
        if (parts.length < 2) {
            return false;
        }
        int targetX = NumberUtils.toInt(parts[0], Integer.MIN_VALUE);
        long createdAt = NumberUtils.toLong(parts[1], 0L);
        return targetX != Integer.MIN_VALUE && createdAt > 0
                && System.currentTimeMillis() - createdAt >= SLIDER_MIN_DURATION_MS
                && Math.abs(x - targetX) <= SliderCaptcha.TOLERANCE;
    }

    public Mono<Boolean> consumeSliderTicket(String ticket, String clientIp) {
        if (StringUtils.isBlank(ticket)) {
            return Mono.just(false);
        }
        return reactiveRedisTemplate.opsForValue().getAndDelete(SLIDER_TICKET_PREFIX + ticket)
                .map(ip -> ip.equals(normalizeIp(clientIp)))
                .defaultIfEmpty(false);
    }

    /**
     * 限流计数：首次计数设置窗口 TTL（窗口内不续期），计数超限返回 false
     */
    public Mono<Boolean> checkLimit(String key, long limit, Duration window) {
        return reactiveRedisTemplate.opsForValue().increment(key)
                .defaultIfEmpty(0L)
                .flatMap(count -> {
                    if (count == 1L) {
                        return reactiveRedisTemplate.expire(key, window).thenReturn(true);
                    }
                    return Mono.just(count <= limit);
                });
    }

    private static String normalizeIp(String clientIp) {
        return StringUtils.defaultIfBlank(clientIp, "unknown");
    }
}
