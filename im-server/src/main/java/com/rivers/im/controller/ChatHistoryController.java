package com.rivers.im.controller;

import com.rivers.core.vo.ResultVO;
import com.rivers.im.service.IChatHistoryService;
import com.rivers.im.service.IChatReadService;
import com.rivers.im.service.IChatReadService.ConversationKey;
import com.rivers.proto.GetChatHistoryReq;
import com.rivers.proto.GetChatHistoryRes;
import org.jspecify.annotations.NullMarked;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("message")
public class ChatHistoryController {

    private final IChatHistoryService chatHistoryService;
    private final IChatReadService chatReadService;

    public ChatHistoryController(IChatHistoryService chatHistoryService,
                                 IChatReadService chatReadService) {
        this.chatHistoryService = chatHistoryService;
        this.chatReadService = chatReadService;
    }

    /**
     * 聊天历史（私聊双向 / 群聊按 groupId），beforeId 游标向前翻页
     */
    @PostMapping("getChatHistory")
    public Mono<ResultVO<GetChatHistoryRes>> getChatHistory(@RequestBody GetChatHistoryReq req) {
        return chatHistoryService.getChatHistory(req);
    }

    /**
     * 删除当前用户视角下的聊天记录（仅对自己隐藏，不影响对方）
     */
    @PostMapping("clearChatHistory")
    public Mono<ResultVO<Void>> clearChatHistory(@RequestBody GetChatHistoryReq req) {
        return chatHistoryService.clearChatHistory(req);
    }

    /**
     * 批量查询会话未读数（key 与前端会话 key 一致：私聊 userId / 群聊 group:{groupId}）
     */
    @PostMapping("unreadCounts")
    @NullMarked
    public Mono<ResultVO<Map<String, Long>>> unreadCounts(
            @RequestBody JsonNode req,
            @RequestHeader(value = "X-User-Id", required = false) String userId) {
        String me = resolveUserId(req, userId);
        if (me.isBlank()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        return chatReadService.unreadCounts(me, parseConversations(req));
    }

    /**
     * 标记单个会话已读（推进已读游标到会话最新消息）
     */
    @PostMapping("markRead")
    @NullMarked
    public Mono<ResultVO<Void>> markRead(
            @RequestBody JsonNode req,
            @RequestHeader(value = "X-User-Id", required = false) String userId) {
        String me = resolveUserId(req, userId);
        if (me.isBlank()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        return chatReadService.markRead(me,
                req.path("chatType").asString(""),
                req.path("targetId").asString(""));
    }

    /**
     * 批量标记已读
     */
    @PostMapping("markAllRead")
    @NullMarked
    public Mono<ResultVO<Void>> markAllRead(
            @RequestBody JsonNode req,
            @RequestHeader(value = "X-User-Id", required = false) String userId) {
        String me = resolveUserId(req, userId);
        if (me.isBlank()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        return chatReadService.markAllRead(me, parseConversations(req));
    }

    private static String resolveUserId(JsonNode req, String headerUserId) {
        if (headerUserId != null && !headerUserId.isBlank()) {
            return headerUserId.trim();
        }
        return req.path("loginUser").path("userId").asString("").trim();
    }

    private static List<ConversationKey> parseConversations(JsonNode req) {
        List<ConversationKey> list = new ArrayList<>();
        JsonNode items = req.path("conversations");
        if (items.isArray()) {
            for (JsonNode item : items) {
                list.add(new ConversationKey(item.path("chatType").asString(""),
                        item.path("targetId").asString("")));
            }
        }
        return list;
    }
}
