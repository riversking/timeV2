package com.rivers.im.service;

import com.rivers.core.vo.ResultVO;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

public interface IChatReadService {

    record ConversationKey(String chatType, String targetId) {
    }

    Mono<ResultVO<Map<String, Long>>> unreadCounts(String userId, List<ConversationKey> conversations);

    Mono<ResultVO<Void>> markRead(String userId, String chatType, String targetId);

    Mono<ResultVO<Void>> markAllRead(String userId, List<ConversationKey> conversations);
}
