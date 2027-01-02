package com.rivers.moment.mq;

import com.rivers.moment.client.ApprovalClient;
import com.rivers.moment.config.MomentRabbitConfig;
import com.rivers.moment.entity.Moment;
import com.rivers.moment.repository.MomentRepository;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * 消费审核流程完成事件：按 review_instance_id 找到动态，查询实例审批结论并 CAS 更新状态。
 * 重复消息/已完成/已删除均影响 0 行，直接 ack。
 *
 * @author rivers
 * @since 2026-11-17
 */
@Component
@Slf4j
public class ReviewResultConsumer {

    private static final String PENDING_REVIEW = "PENDING_REVIEW";
    private static final String INSTANCE_COMPLETED = "INSTANCE_COMPLETED";
    private static final String MOMENT_KEY_PREFIX = "moment:";
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final MomentRepository momentRepository;
    private final ApprovalClient approvalClient;
    private final ObjectMapper objectMapper;

    public ReviewResultConsumer(MomentRepository momentRepository,
                                ApprovalClient approvalClient,
                                ObjectMapper objectMapper) {
        this.momentRepository = momentRepository;
        this.approvalClient = approvalClient;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = MomentRabbitConfig.APPROVAL_EVENT_QUEUE,
            containerFactory = MomentRabbitConfig.LISTENER_FACTORY)
    public void onApprovalEvent(Message message) {
        Map<String, Object> root = objectMapper.readValue(message.getBody(), MAP_TYPE);
        Map<String, Object> metadata = root.get("metadata") instanceof Map<?, ?> map
                ? castMap(map) : Map.of();
        if (!INSTANCE_COMPLETED.equals(text(metadata.get("eventType")))) {
            return;
        }
        long instanceId = number(metadata.get("instanceId"));
        if (instanceId <= 0) {
            return;
        }
        String instanceNo = text(metadata.get("instanceNo"));
        String businessKey = text(metadata.get("businessKey"));

        Moment moment = momentRepository.findByReviewInstanceId(String.valueOf(instanceId))
                .block(Duration.ofSeconds(5));
        if (moment == null) {
            // 实例绑定晚于流程结束时的竞态：按业务主键回查；仍未绑定则抛出触发重试
            moment = findMomentByBusinessKey(businessKey);
            if (moment == null) {
                if (businessKey.startsWith(MOMENT_KEY_PREFIX)) {
                    throw new IllegalStateException(
                            "动态尚未绑定审核实例，等待重试: " + businessKey);
                }
                log.info("[review-result] 忽略事件 instanceId={}（无对应动态）", instanceId);
                return;
            }
        }
        if (!PENDING_REVIEW.equals(moment.getStatus())) {
            log.info("[review-result] 忽略事件 instanceId={}（动态状态 {}）",
                    instanceId, moment.getStatus());
            return;
        }
        String resolvedInstanceNo = StringUtils.defaultIfBlank(instanceNo, moment.getReviewInstanceNo());
        if (StringUtils.isBlank(resolvedInstanceNo)) {
            log.warn("[review-result] 事件缺少实例编号 momentId={}, instanceId={}",
                    moment.getId(), instanceId);
            return;
        }
        ApprovalClient.ReviewResult result = approvalClient
                .getResult(resolvedInstanceNo)
                .block(Duration.ofSeconds(10));
        boolean approved = result != null && "APPROVED".equalsIgnoreCase(result.approvalResult());
        if (approved) {
            Long rows = momentRepository.approveIfPending(moment.getId(),
                    moment.getReviewRound(), LocalDateTime.now())
                    .block(Duration.ofSeconds(5));
            log.info("[review-result] 审核通过 momentId={}, rows={}", moment.getId(), rows);
            return;
        }
        String comment = result == null ? "" : StringUtils.defaultIfBlank(
                result.approvalComment(), "审核未通过");
        Long rows = momentRepository.rejectIfPending(moment.getId(), moment.getReviewRound(),
                StringUtils.abbreviate(comment, 500), LocalDateTime.now())
                .block(Duration.ofSeconds(5));
        log.info("[review-result] 审核驳回 momentId={}, rows={}, reason={}",
                moment.getId(), rows, comment);
    }

    /**
     * 按业务主键 moment:{id}:{round} 回查动态（实例绑定竞态兜底），round 不匹配视为过期事件
     */
    private Moment findMomentByBusinessKey(String businessKey) {
        if (StringUtils.isBlank(businessKey) || !businessKey.startsWith(MOMENT_KEY_PREFIX)) {
            return null;
        }
        String[] parts = businessKey.split(":");
        if (parts.length < 3) {
            return null;
        }
        if (!NumberUtils.isParsable(parts[1]) || !NumberUtils.isParsable(parts[2])) {
            return null;
        }
        long momentId = Long.parseLong(parts[1]);
        int round = Integer.parseInt(parts[2]);
        Moment moment = momentRepository.findById(momentId).block(Duration.ofSeconds(5));
        return moment != null && Objects.equals(moment.getReviewRound(), round) ? moment : null;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Map<?, ?> map) {
        return (Map<String, Object>) map;
    }

    private long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}