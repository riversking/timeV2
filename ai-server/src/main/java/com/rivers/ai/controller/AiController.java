package com.rivers.ai.controller;

import com.rivers.ai.ChatReq;
import com.rivers.ai.ConversationPageRes;
import com.rivers.ai.ConversationReq;
import com.rivers.ai.LoginUser;
import com.rivers.ai.MessagePageRes;
import com.rivers.ai.MessagesReq;
import com.rivers.ai.PageReq;
import com.rivers.ai.SkillListReq;
import com.rivers.ai.SkillRes;
import com.rivers.ai.SkillToggleReq;
import com.rivers.ai.service.AiChatService;
import com.rivers.ai.service.SkillService;
import com.rivers.core.util.JsonUtils;
import com.rivers.core.vo.ResultVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiChatService aiChatService;

    private final SkillService skillService;

    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chat(@RequestBody ChatReq req) {
        String userId = userIdOf(req == null ? null : req.getLoginUser());
        if (!StringUtils.hasText(userId)) {
            return Flux.just(unauthorizedEvent());
        }
        return aiChatService.chat(userId, req);
    }

    @PostMapping("/skills")
    public Mono<ResultVO<List<SkillRes>>> skills(
            @RequestBody(required = false) SkillListReq req) {
        String userId = userIdOf(req == null ? null : req.getLoginUser());
        return skillService.skillsOf(userId).map(ResultVO::ok);
    }

    @PostMapping("/skills/toggle")
    public Mono<ResultVO<Void>> toggleSkill(@RequestBody SkillToggleReq req) {
        if (req == null) {
            return Mono.just(ResultVO.fail("参数错误"));
        }
        return skillService.toggle(userIdOf(req.getLoginUser()), req.getKey(), req.getEnabled());
    }

    @PostMapping("/conversation/page")
    public Mono<ResultVO<ConversationPageRes>> pageConversations(
            @RequestBody(required = false) PageReq req) {
        String userId = userIdOf(req == null ? null : req.getLoginUser());
        if (!StringUtils.hasText(userId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        return aiChatService.pageConversations(userId, req);
    }

    @PostMapping("/conversation/messages")
    public Mono<ResultVO<MessagePageRes>> pageMessages(@RequestBody MessagesReq req) {
        String userId = userIdOf(req == null ? null : req.getLoginUser());
        if (!StringUtils.hasText(userId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        return aiChatService.pageMessages(userId, req);
    }

    @PostMapping("/conversation/delete")
    public Mono<ResultVO<Void>> deleteConversation(@RequestBody ConversationReq req) {
        String userId = userIdOf(req == null ? null : req.getLoginUser());
        if (!StringUtils.hasText(userId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        return aiChatService.deleteConversation(userId, req);
    }

    private String userIdOf(LoginUser loginUser) {
        return loginUser == null ? "" : loginUser.getUserId();
    }

    private ServerSentEvent<String> unauthorizedEvent() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("code", "UNAUTHORIZED");
        data.put("message", "未登录");
        return ServerSentEvent.builder(JsonUtils.toJson(data)).event("error").build();
    }
}