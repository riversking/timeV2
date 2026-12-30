package com.rivers.ai.client;

import com.rivers.core.vo.ResultVO;
import com.rivers.moment.GetMySocialReq;
import com.rivers.moment.GetMySocialRes;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import reactor.core.publisher.Mono;

/**
 * moment-server 声明式 HTTP 客户端（Spring {@code @HttpExchange}）。
 * 请求/响应体直接使用 proto 类型，用户身份放在请求体的 loginUser 字段中。
 */
@HttpExchange(url = "http://moment-server")
public interface MomentServerClient {

    @PostExchange("/moment/getMySocial")
    Mono<ResultVO<GetMySocialRes>> getMySocial(@RequestBody GetMySocialReq req);
}