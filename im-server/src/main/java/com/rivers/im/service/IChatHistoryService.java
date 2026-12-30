package com.rivers.im.service;

import com.rivers.core.vo.ResultVO;
import com.rivers.proto.GetChatHistoryReq;
import com.rivers.proto.GetChatHistoryRes;
import reactor.core.publisher.Mono;

public interface IChatHistoryService {

    Mono<ResultVO<GetChatHistoryRes>> getChatHistory(GetChatHistoryReq req);

    Mono<ResultVO<Void>> clearChatHistory(GetChatHistoryReq req);
}