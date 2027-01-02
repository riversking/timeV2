package com.rivers.gateway.support;


import com.rivers.core.constant.SessionConstant;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
public class BodyRewriteDecorator extends ServerHttpRequestDecorator {

private final ServerWebExchange exchange;
private final ObjectMapper objectMapper;
    private final AtomicReference<@Nullable Mono<byte[]>> rewrittenBody = new AtomicReference<>();

    public BodyRewriteDecorator(ServerHttpRequest delegate, ServerWebExchange exchange, ObjectMapper objectMapper) {
        super(delegate);
        this.exchange = exchange;
        this.objectMapper = objectMapper;
    }

    @Override
    public Flux<DataBuffer> getBody() {
        var loginUser = exchange.getAttribute(com.rivers.gateway.constant.GatewayConstants.ATTR_LOGIN_USER);
        // 预检：非 JSON 直接透传，不做任何缓冲
        var contentType = getHeaders().getContentType();
        if (!GatewayFilterSupport.isJsonContentType(contentType)) {
            return super.getBody();
        }
        // 预检：Content-Length 超过阈值直接拒绝。
        // 不能透传：透传会绕过 loginUser 覆盖，下游可能信任客户端伪造的身份
        if (super.getHeaders().getContentLength() > com.rivers.gateway.constant.GatewayConstants.MAX_BODY_BUFFER_SIZE) {
            GatewayFilterSupport.logOversizedBody(getHeaders(), getURI().getPath());
            return Flux.error(new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE,
                    "请求体超过 " + com.rivers.gateway.constant.GatewayConstants.MAX_BODY_BUFFER_SIZE + " 字节限制"));
        }
        // 只缓冲一次：getBody() 可能被多次调用，重复 join 会读到空 body。
        // AtomicReference 懒加载保证并发安全；竞态中未中标的 Mono 不会被订阅，无副作用
        var cached = rewrittenBody.updateAndGet(current ->
                current != null ? current : rewriteBody(loginUser).cache());
        // 静态收口：运算符恒返回非空，此分支仅用于空值分析；兜底返回原始 body 不破坏语义
        if (cached == null) {
            return super.getBody();
        }
        return cached.map(bytes -> exchange.getResponse().bufferFactory().wrap(bytes)).flux();
    }

    private Mono<byte[]> rewriteBody(@Nullable Object loginUser) {
        // 有上限 join：chunked/无 Content-Length 时也不会无限缓冲，
        // 超限抛 DataBufferLimitException（Spring 会释放已收集的 buffer）。
        // 带 Content-Length 的超大 body 已在 getBody 预检处透传，根本不会走到这里
        return DataBufferUtils.join(super.getBody(), com.rivers.gateway.constant.GatewayConstants.MAX_BODY_BUFFER_SIZE)
                .timeout(com.rivers.gateway.constant.GatewayConstants.BODY_READ_TIMEOUT)
                .map(BodyRewriteDecorator::drainBuffer)
                .flatMap(bytes -> Mono.fromCallable(() -> rewriteLoginUser(bytes, loginUser))
                        .subscribeOn(Schedulers.boundedElastic()))
                // 空 Body：登录用户降级为仅含 loginUser 的 JSON；匿名请求保持空体
                .switchIfEmpty(Mono.fromCallable(() -> {
                            if (loginUser == null) {
                                return new byte[0];
                            }
                            ObjectNode emptyJson = objectMapper.createObjectNode();
                            emptyJson.set(com.rivers.gateway.constant.GatewayConstants.LOGIN_USER, objectMapper.valueToTree(loginUser));
                            return objectMapper.writeValueAsBytes(emptyJson);
                        })
                        .subscribeOn(Schedulers.boundedElastic()))
                .onErrorMap(DataBufferLimitException.class,
                        e -> new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE,
                                "请求体超过 " + com.rivers.gateway.constant.GatewayConstants.MAX_BODY_BUFFER_SIZE + " 字节限制", e))
                .onErrorMap(TimeoutException.class,
                        e -> new ResponseStatusException(HttpStatus.REQUEST_TIMEOUT,
                                "请求体读取超时", e))
                // 解析/重写失败必须 fail-closed，绝不放行原始请求体（可能携带伪造 loginUser）
                .onErrorMap(e -> e instanceof ResponseStatusException ? e
                        : new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "请求体解析失败", e));
    }

    private static byte[] drainBuffer(DataBuffer dataBuffer) {
        byte[] bytes = new byte[dataBuffer.readableByteCount()];
        dataBuffer.read(bytes);
        DataBufferUtils.release(dataBuffer);
        return bytes;
    }

    /**
     * 有身份：覆盖 loginUser；匿名：删除客户端自带的 loginUser（服务端只信任网关注入值）。
     */
    private byte[] rewriteLoginUser(byte[] bytes, @Nullable Object loginUser) {
        JsonNode jsonNode = objectMapper.readTree(bytes);
        if (jsonNode.isObject()) {
            if (loginUser == null) {
                ((ObjectNode) jsonNode).remove(com.rivers.gateway.constant.GatewayConstants.LOGIN_USER);
            } else {
                ((ObjectNode) jsonNode).set(com.rivers.gateway.constant.GatewayConstants.LOGIN_USER, objectMapper.valueToTree(loginUser));
            }
        }
        return objectMapper.writeValueAsBytes(jsonNode);
    }

    @Override
    public HttpHeaders getHeaders() {
        var headers = new HttpHeaders();
        headers.putAll(super.getHeaders());
        // 仅当 body 确实会被重写（JSON 且未超限透传）时才必须移除旧 Content-Length；
        // 透传分支保留原始长度头，避免无谓地退化为 chunked
        var contentType = super.getHeaders().getContentType();
        if (GatewayFilterSupport.isJsonContentType(contentType)
                && super.getHeaders().getContentLength() <= com.rivers.gateway.constant.GatewayConstants.MAX_BODY_BUFFER_SIZE) {
            headers.remove(HttpHeaders.CONTENT_LENGTH);
        }
        return headers;
    }

    }
