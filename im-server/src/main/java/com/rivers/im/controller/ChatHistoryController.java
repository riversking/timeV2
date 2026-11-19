package com.rivers.im.controller;

import com.rivers.core.vo.ResultVO;
import com.rivers.im.service.IChatHistoryService;
import com.rivers.proto.GetChatHistoryReq;
import com.rivers.proto.GetChatHistoryRes;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("message")
public class ChatHistoryController {

    private final IChatHistoryService chatHistoryService;

    public ChatHistoryController(IChatHistoryService chatHistoryService) {
        this.chatHistoryService = chatHistoryService;
    }

    /**
     * 聊天历史（私聊双向 / 群聊按 groupId），beforeId 游标向前翻页
     */
    @PostMapping("getChatHistory")
    public Mono<ResultVO<GetChatHistoryRes>> getChatHistory(@RequestBody GetChatHistoryReq req) {
        return chatHistoryService.getChatHistory(req);
    }
}