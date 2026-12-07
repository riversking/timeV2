package com.rivers.ai.controller;

import com.rivers.ai.dto.ChatReq;
import com.rivers.ai.dto.ConversationPageRes;
import com.rivers.ai.dto.ConversationReq;
import com.rivers.ai.dto.MessagePageRes;
import com.rivers.ai.dto.MessagesReq;
import com.rivers.ai.dto.PageReq;
import com.rivers.ai.dto.SkillToggleReq;
import com.rivers.ai.dto.SkillVO;
import com.rivers.ai.service.AiChatService;
import com.rivers.ai.service.SkillService;
import com.rivers.core.util.JsonUtils;
import com.rivers.core.vo.ResultVO;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/ai")
public class AiController {

    private static final String USER_HEADER = "X-User-Id";

    private final AiChatService aiChatService;

    private final SkillService skillService;

    public AiController(AiChatService aiChatService, SkillService skillService) {
        this.aiChatService = aiChatService;
        this.skillService = skillService;
    }

    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chat(
            @RequestHeader(value = USER_HEADER, required = false) String userId,
            @RequestBody ChatReq req) {
        if (!StringUtils.hasText(userId)) {
            return Flux.just(unauthorizedEvent());
        }
        return aiChatService.chat(userId, req);
    }

    @GetMapping("/skills")
    public Mono<ResultVO<List<SkillVO>>> skills(
            @RequestHeader(value = USER_HEADER, required = false) String userId) {
        return skillService.skillsOf(userId).map(ResultVO::ok);
    }

    @PostMapping("/skills/toggle")
    public Mono<ResultVO<Void>> toggleSkill(
            @RequestHeader(value = USER_HEADER, required = false) String userId,
            @RequestBody SkillToggleReq req) {
        if (req == null) {
            return Mono.just(ResultVO.fail("参数错误"));
        }
        return skillService.toggle(userId, req.key(), req.enabled());
    }

    @PostMapping("/conversation/page")
    public Mono<ResultVO<ConversationPageRes>> pageConversations(
            @RequestHeader(value = USER_HEADER, required = false) String userId,
            @RequestBody(required = false) PageReq req) {
        if (!StringUtils.hasText(userId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        return aiChatService.pageConversations(userId, req);
    }

    @PostMapping("/conversation/messages")
    public Mono<ResultVO<MessagePageRes>> pageMessages(
            @RequestHeader(value = USER_HEADER, required = false) String userId,
            @RequestBody MessagesReq req) {
        if (!StringUtils.hasText(userId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        return aiChatService.pageMessages(userId, req);
    }

    @PostMapping("/conversation/delete")
    public Mono<ResultVO<Void>> deleteConversation(
            @RequestHeader(value = USER_HEADER, required = false) String userId,
            @RequestBody ConversationReq req) {
        if (!StringUtils.hasText(userId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        return aiChatService.deleteConversation(userId, req);
    }

    private ServerSentEvent<String> unauthorizedEvent() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("code", "UNAUTHORIZED");
        data.put("message", "未登录");
        return ServerSentEvent.builder(JsonUtils.toJson(data)).event("error").build();
    }
}