package com.rivers.moment.event;

import com.rivers.moment.entity.Moment;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 动态领域事件（写入 outbox 的 JSON 体）
 *
 * @author rivers
 * @since 2026-11-17
 */
public record MomentDomainEvent(String eventId, String eventType, LocalDateTime occurredAt,
                                long momentId, int round, String authorId, String authorName,
                                String contentPreview, List<String> images, String bizKey) {

    public static final String REVIEW_REQUESTED = "REVIEW_REQUESTED";

    public static MomentDomainEvent reviewRequested(Moment moment, List<String> images) {
        return new MomentDomainEvent(
                UUID.randomUUID().toString(),
                REVIEW_REQUESTED,
                LocalDateTime.now(),
                moment.getId(),
                moment.getReviewRound(),
                moment.getUserId(),
                moment.getUserName(),
                moment.getContent(),
                images == null ? List.of() : images,
                bizKey(moment.getId(), moment.getReviewRound()));
    }

    public static String bizKey(long momentId, int round) {
        return "moment:" + momentId + ":" + round;
    }
}