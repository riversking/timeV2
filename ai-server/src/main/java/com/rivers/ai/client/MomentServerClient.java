package com.rivers.ai.client;

import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * moment-server 声明式 HTTP 客户端（Spring {@code @HttpExchange}）。
 * 用于查询当前登录用户的关注/粉丝与已加入的球队社区，userId 由工具上下文透传。
 */
@HttpExchange(url = "http://moment-server")
public interface MomentServerClient {

    @PostExchange("/moment/getMySocial")
    Mono<String> getMySocial(@RequestHeader("X-User-Id") String userId,
                             @RequestBody Map<String, Object> body);
}