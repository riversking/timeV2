package com.rivers.moment.client;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * approval-server 调用封装：发起审核前先按 businessKey 查运行中实例，保证重投不重复建流程。
 *
 * @author rivers
 * @since 2026-11-17
 */
@Component
@Slf4j
public class ApprovalClient {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final WebClient webClient;
    private final String gatewaySecret;

    public ApprovalClient(
            @Value("${moment.review.approval-url:http://approval-server:8003}") String baseUrl,
            @Value("${rivers.gateway.secret:${RIVERS_GATEWAY_SECRET:}}") String gatewaySecret) {
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("X-Gateway-Secret", StringUtils.defaultString(gatewaySecret))
                .build();
        this.gatewaySecret = gatewaySecret;
    }

    public Mono<ApprovalInstance> findRunning(String businessKey) {
        return post("/flowInstance/listByBusinessKey", Map.of("businessKey", businessKey))
                .flatMap(root -> {
                    Map<String, Object> data = data(root);
                    Object instances = data.get("instances");
                    if (instances instanceof List<?> list && !list.isEmpty()
                            && list.get(0) instanceof Map<?, ?> first) {
                        return Mono.just(toInstance(first));
                    }
                    return Mono.empty();
                });
    }

    public Mono<ApprovalInstance> startReview(Map<String, Object> request) {
        return post("/flow/startProcess", request)
                .map(root -> toInstance(data(root)));
    }

    public Mono<ReviewResult> getResult(String instanceNo) {
        return post("/flowInstance/getByNo", Map.of("instanceNo", instanceNo))
                .map(root -> {
                    Map<String, Object> data = data(root);
                    return new ReviewResult(
                            StringUtils.defaultString(text(data.get("approvalResult"))),
                            StringUtils.defaultString(text(data.get("approvalComment"))));
                });
    }

    private Mono<Map<String, Object>> post(String path, Object body) {
        if (StringUtils.isBlank(gatewaySecret)) {
            return Mono.error(new IllegalStateException("缺少网关密钥，无法调用审核服务"));
        }
        return webClient.post().uri(path)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(MAP_TYPE)
                .timeout(Duration.ofSeconds(10))
                .flatMap(root -> {
                    Object code = root.get("code");
                    if (code instanceof Number number && number.intValue() == 200) {
                        return Mono.just(root);
                    }
                    return Mono.error(new IllegalStateException(
                            "审核服务返回失败: " + root.get("message")));
                });
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> data(Map<String, Object> root) {
        Object data = root.get("data");
        return data instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private ApprovalInstance toInstance(Map<?, ?> map) {
        long id = map.get("instanceId") instanceof Number n ? n.longValue()
                : map.get("id") instanceof Number n2 ? n2.longValue() : 0L;
        return new ApprovalInstance(id, text(map.get("instanceNo")));
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    public record ApprovalInstance(long instanceId, String instanceNo) {
    }

    public record ReviewResult(String approvalResult, String approvalComment) {
    }
}