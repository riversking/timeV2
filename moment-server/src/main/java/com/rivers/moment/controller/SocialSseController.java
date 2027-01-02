package com.rivers.moment.controller;

import com.rivers.moment.service.impl.SocialSseService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;

/**
 * 社交变更 SSE 订阅（身份由网关注入的 X-User-Id 提供）
 */
@RestController
@RequestMapping("social")
public class SocialSseController {

    private final SocialSseService socialSseService;

    public SocialSseController(SocialSseService socialSseService) {
        this.socialSseService = socialSseService;
    }

    @GetMapping(value = "stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<SocialSseService.SocialChangeEvent>> stream(
            @RequestHeader(value = "X-User-Id", required = false) String userId) {
        if (StringUtils.isBlank(userId)) {
            return Flux.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "缺少登录身份"));
        }
        return socialSseService.subscribe(userId);
    }
}
