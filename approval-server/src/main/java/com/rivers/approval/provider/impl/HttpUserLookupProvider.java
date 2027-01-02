package com.rivers.approval.provider.impl;

import com.rivers.approval.provider.UserLookupProvider;

import com.rivers.approval.client.UserServiceClient;
import com.rivers.core.vo.ResultVO;
import com.rivers.proto.UserDetailRes;
import com.rivers.proto.UserReq;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;

/**
 * 用户存在性查询默认实现：经 {@code @HttpExchange} 声明式客户端（UserServiceClient）
 * 调 user-server /user/getUserDetail。
 * <p>
 * 服务地址见 UserServiceClient 的 @HttpExchange（http://user-server，经 nacos 服务发现解析）；
 * 超时由 approval.user-lookup.timeout-ms 控制（默认 3000ms，需覆盖首次调用的服务发现冷启动开销），
 * 失败重试 1 次。
 * <p>
 * 仅“明确不存在”（业务 code != 200）才降级为字面处理人；超时/服务不可用/协议异常
 * 一律抛错，由流程失败重试承接，避免把真实用户静默降级成不存在的字面账号。
 */
@Component
@Slf4j
public class HttpUserLookupProvider implements UserLookupProvider {

    private static final Duration RETRY_DELAY = Duration.ofMillis(500);

    private final UserServiceClient userServiceClient;
    private final Duration timeout;

    public HttpUserLookupProvider(UserServiceClient userServiceClient,
            @Value("${approval.user-lookup.timeout-ms:3000}") long timeoutMs) {
        this.userServiceClient = userServiceClient;
        this.timeout = Duration.ofMillis(timeoutMs);
    }

    @Override
    public Mono<Boolean> exists(String userId) {
        if (userId == null || userId.isBlank()) {
            return Mono.just(false);
        }
        return userServiceClient.getUserDetail(UserReq.newBuilder().setUserId(userId).build())
                .timeout(timeout)
                .retryWhen(Retry.fixedDelay(1, RETRY_DELAY))
                .map(this::found)
                .onErrorMap(e -> {
                    log.error("[UserLookup] 用户存在性查询失败 userId={}, cause={}",
                            userId, e.toString());
                    return e instanceof IllegalStateException
                            ? e : new IllegalStateException("用户存在性查询失败: " + userId, e);
                });
    }

    /**
     * 存在 → true；业务明确不存在（code != 200）→ false；
     * 空响应或 200 缺数据视为协议异常，抛错触发重试而不是静默降级。
     */
    private boolean found(ResultVO<UserDetailRes> result) {
        if (result == null) {
            throw new IllegalStateException("用户查询响应为空");
        }
        if (Integer.valueOf(200).equals(result.getCode())) {
            if (result.getData() == null) {
                throw new IllegalStateException("用户查询响应缺少数据");
            }
            return true;
        }
        return false;
    }
}