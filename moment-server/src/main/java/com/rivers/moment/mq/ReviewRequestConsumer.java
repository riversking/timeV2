package com.rivers.moment.mq;

import com.rivers.moment.client.ApprovalClient;
import com.rivers.moment.config.MomentRabbitConfig;
import com.rivers.moment.entity.Moment;
import com.rivers.moment.repository.MomentRepository;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * 消费审核请求事件：调用 approval-server 发起 moment_publish 流程并回写实例ID。
 * 先按 businessKey 查运行中实例，重投时不会重复建流程。
 *
 * @author rivers
 * @since 2026-11-17
 */
@Component
@Slf4j
public class ReviewRequestConsumer {

    private static final String PENDING_REVIEW = "PENDING_REVIEW";
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ApprovalClient approvalClient;
    private final MomentRepository momentRepository;
    private final ObjectMapper objectMapper;

    /** 审核人：支持逗号分隔多人，ANY_ONE 模式下任一人通过即推进 */
    public ReviewRequestConsumer(ApprovalClient approvalClient,
                                 MomentRepository momentRepository,
                                 ObjectMapper objectMapper) {
        this.approvalClient = approvalClient;
        this.momentRepository = momentRepository;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = MomentRabbitConfig.REVIEW_REQUEST_QUEUE,
            containerFactory = MomentRabbitConfig.LISTENER_FACTORY)
    public void onRequested(String payload) {
        Map<String, Object> event = objectMapper.readValue(payload, MAP_TYPE);
        long momentId = number(event.get("momentId"));
        int round = (int) number(event.get("round"));
        String bizKey = text(event.get("bizKey"));
        if (momentId <= 0 || bizKey.isEmpty()) {
            log.warn("[review-request] 非法事件 payload={}", payload);
            return;
        }
        Moment moment = momentRepository.findById(momentId).block(Duration.ofSeconds(5));
        if (moment == null || Integer.valueOf(1).equals(moment.getIsDeleted())
                || !PENDING_REVIEW.equals(moment.getStatus())
                || !Integer.valueOf(round).equals(moment.getReviewRound())
                || StringUtils.isNotBlank(moment.getReviewInstanceId())) {
            log.info("[review-request] 跳过 momentId={}, round={}, status={}, instance={}",
                    momentId, round, moment == null ? "null" : moment.getStatus(),
                    moment == null ? "" : moment.getReviewInstanceId());
            return;
        }
        ApprovalClient.ApprovalInstance instance = approvalClient.findRunning(bizKey)
                .switchIfEmpty(approvalClient.startReview(buildRequest(moment, event, bizKey)))
                .block(Duration.ofSeconds(20));
        if (instance == null || instance.instanceId() <= 0) {
            throw new IllegalStateException("发起审核失败 momentId=" + momentId);
        }
        Long bound = momentRepository.bindReviewInstance(momentId,
                String.valueOf(instance.instanceId()), instance.instanceNo())
                .block(Duration.ofSeconds(5));
        if (bound == null || bound == 0) {
            log.info("[review-request] 实例已绑定或状态已变更 momentId={}", momentId);
            return;
        }
        log.info("[review-request] 已发起审核 momentId={}, instanceId={}, instanceNo={}",
                momentId, instance.instanceId(), instance.instanceNo());
    }

    private Map<String, Object> buildRequest(Moment moment, Map<String, Object> event, String bizKey) {
        String preview = StringUtils.abbreviate(
                StringUtils.defaultString(text(event.get("contentPreview"))), 120);
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("momentId", moment.getId());
        variables.put("round", moment.getReviewRound());
        variables.put("authorName", moment.getUserName());
        variables.put("contentPreview", preview);
        variables.put("images", firstImages(event.get("images")));
        variables.put("riskLevel", moment.getRiskLevel());

        Map<String, Object> loginUser = new LinkedHashMap<>();
        loginUser.put("userId", moment.getUserId());
        loginUser.put("username", StringUtils.defaultIfBlank(moment.getUserName(), moment.getUserId()));

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("definitionKey", "moment_publish");
        request.put("title", "动态审核：" + (StringUtils.isBlank(preview) ? "图片动态" : preview));
        request.put("businessKey", bizKey);
        request.put("initiator", moment.getUserId());
        request.put("initiatorName", StringUtils.defaultIfBlank(moment.getUserName(), moment.getUserId()));
        request.put("variables", objectMapper.writeValueAsString(variables));
        request.put("loginUser", loginUser);
        return request;
    }

    private List<?> firstImages(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().limit(3).toList();
        }
        return List.of();
    }

    private long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}