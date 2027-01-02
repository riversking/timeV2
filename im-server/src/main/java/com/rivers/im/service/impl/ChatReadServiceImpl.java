package com.rivers.im.service.impl;

import com.rivers.core.vo.ResultVO;
import com.rivers.im.mapper.TimerChatReadCursorMapper;
import com.rivers.im.mapper.TimerGroupMemberMapper;
import com.rivers.im.mapper.TimerMessageMapper;
import com.rivers.im.service.IChatReadService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@NullMarked
public class ChatReadServiceImpl implements IChatReadService {

    private static final String TYPE_PRIVATE = "private";
    private static final String TYPE_GROUP = "group";
    private static final String READ_KEY_PREFIX = "im:chat:read:";
    private static final Duration READ_CURSOR_TTL = Duration.ofDays(90);

    private final TimerMessageMapper messageMapper;
    private final TimerGroupMemberMapper groupMemberMapper;
    private final TimerChatReadCursorMapper readCursorMapper;
    private final ReactiveStringRedisTemplate redisTemplate;

    @Override
    public Mono<ResultVO<Map<String, Long>>> unreadCounts(String userId, List<ConversationKey> conversations) {
        if (conversations == null || conversations.isEmpty()) {
            return Mono.just(ResultVO.ok(Map.of()));
        }
        return Flux.fromIterable(conversations)
                .concatMap(conv -> unreadCountOf(userId, conv)
                        .map(count -> Map.entry(resultKey(conv), count)))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> b))
                .map(ResultVO::ok)
                .onErrorResume(e -> {
                    log.error("获取未读数量失败: userId={}", userId, e);
                    return Mono.just(ResultVO.fail("获取未读数量失败"));
                });
    }

    @Override
    public Mono<ResultVO<Void>> markRead(String userId, String chatType, String targetId) {
        ConversationKey conv = new ConversationKey(StringUtils.trimToEmpty(chatType),
                StringUtils.trimToEmpty(targetId));
        return markReadInternal(userId, conv)
                .thenReturn(ResultVO.<Void>ok())
                .onErrorResume(e -> {
                    log.error("标记已读失败: userId={}, chatType={}, targetId={}",
                            userId, chatType, targetId, e);
                    return Mono.just(ResultVO.fail("标记已读失败"));
                });
    }

    @Override
    public Mono<ResultVO<Void>> markAllRead(String userId, List<ConversationKey> conversations) {
        if (conversations == null || conversations.isEmpty()) {
            return Mono.just(ResultVO.ok());
        }
        return Flux.fromIterable(conversations)
                .concatMap(conv -> markReadInternal(userId, conv)
                        .onErrorResume(e -> {
                            log.warn("批量标记已读跳过异常会话: userId={}, conv={}", userId, conv, e);
                            return Mono.empty();
                        }))
                .then()
                .thenReturn(ResultVO.<Void>ok());
    }

    private Mono<Long> unreadCountOf(String userId, ConversationKey raw) {
        ConversationKey conv = normalize(raw);
        if (conv == null) {
            return Mono.just(0L);
        }
        if (TYPE_PRIVATE.equals(conv.chatType())) {
            if (conv.targetId().equals(userId)) {
                return Mono.just(0L);
            }
            return readCursor(userId, conv)
                    .flatMap(cursor -> messageMapper.countPrivateUnread(userId, conv.targetId(), cursor))
                    .defaultIfEmpty(0L);
        }
        long groupId = parseGroupId(conv.targetId());
        if (groupId <= 0) {
            return Mono.just(0L);
        }
        return groupMemberMapper.selectByGroupIdAndUserId(groupId, userId)
                .flatMap(member -> readCursor(userId, conv)
                        .flatMap(cursor -> messageMapper.countGroupUnread(groupId, userId, cursor)))
                .defaultIfEmpty(0L);
    }

    private Mono<Void> markReadInternal(String userId, ConversationKey raw) {
        ConversationKey conv = normalize(raw);
        if (conv == null) {
            return Mono.error(new IllegalArgumentException("会话参数不合法"));
        }
        if (TYPE_PRIVATE.equals(conv.chatType())) {
            if (conv.targetId().equals(userId)) {
                return Mono.error(new IllegalArgumentException("会话对象不合法"));
            }
            return messageMapper.maxPrivateMessageId(userId, conv.targetId())
                    .defaultIfEmpty(0L)
                    .flatMap(maxId -> saveCursor(userId, conv, maxId));
        }
        long groupId = parseGroupId(conv.targetId());
        if (groupId <= 0) {
            return Mono.error(new IllegalArgumentException("群组ID不合法"));
        }
        return groupMemberMapper.selectByGroupIdAndUserId(groupId, userId)
                .flatMap(member -> messageMapper.maxGroupMessageId(groupId)
                        .defaultIfEmpty(0L)
                        .flatMap(maxId -> saveCursor(userId, conv, maxId)))
                .switchIfEmpty(Mono.error(new IllegalArgumentException("不在该群组中")));
    }

    private ConversationKey normalize(ConversationKey conv) {
        if (conv == null) {
            return null;
        }
        String chatType = StringUtils.trimToEmpty(conv.chatType());
        String targetId = StringUtils.trimToEmpty(conv.targetId());
        if (targetId.isEmpty()) {
            return null;
        }
        if (!TYPE_PRIVATE.equals(chatType) && !TYPE_GROUP.equals(chatType)) {
            return null;
        }
        return new ConversationKey(chatType, targetId);
    }

    private String resultKey(ConversationKey conv) {
        ConversationKey normalized = normalize(conv);
        if (normalized == null) {
            return "";
        }
        return TYPE_GROUP.equals(normalized.chatType())
                ? TYPE_GROUP + ":" + normalized.targetId()
                : normalized.targetId();
    }

    private Mono<Long> readCursor(String userId, ConversationKey conv) {
        return readCursorMapper.findCursor(userId, conv.chatType(), conv.targetId())
                .defaultIfEmpty(0L)
                .flatMap(cursor -> cursor > 0 ? Mono.just(cursor) : migrateLegacyCursor(userId, conv))
                .onErrorResume(e -> {
                    log.warn("读取数据库已读游标失败，回退 Redis: userId={}, conv={}", userId, conv, e);
                    return readRedisCursor(userId, conv);
                });
    }

    private Mono<Long> migrateLegacyCursor(String userId, ConversationKey conv) {
        return readRedisCursor(userId, conv)
                .flatMap(cursor -> cursor > 0
                        ? readCursorMapper.upsertCursor(userId, conv.chatType(), conv.targetId(), cursor)
                                .thenReturn(cursor)
                        : Mono.just(0L));
    }

    private Mono<Long> readRedisCursor(String userId, ConversationKey conv) {
        return redisTemplate.opsForValue().get(readKey(userId, conv))
                .map(this::parseLong)
                .defaultIfEmpty(0L)
                .onErrorResume(e -> {
                    log.warn("读取 Redis 已读游标失败: userId={}, conv={}", userId, conv, e);
                    return Mono.just(0L);
                });
    }

    private Mono<Void> saveCursor(String userId, ConversationKey conv, long messageId) {
        long cursor = Math.max(messageId, 0L);
        return readCursorMapper.upsertCursor(userId, conv.chatType(), conv.targetId(), cursor)
                .then(mirrorRedisCursor(userId, conv, cursor));
    }

    private Mono<Void> mirrorRedisCursor(String userId, ConversationKey conv, long cursor) {
        return redisTemplate.opsForValue()
                .set(readKey(userId, conv), String.valueOf(cursor), READ_CURSOR_TTL)
                .onErrorResume(e -> {
                    log.warn("回写 Redis 已读游标失败: userId={}, conv={}", userId, conv, e);
                    return Mono.just(false);
                })
                .then();
    }

    private static String readKey(String userId, ConversationKey conv) {
        return READ_KEY_PREFIX + userId + ":" + conv.chatType() + ":" + conv.targetId();
    }

    private static long parseGroupId(String targetId) {
        if (!StringUtils.isNumeric(targetId) || targetId.length() > 18) {
            return -1L;
        }
        return Long.parseLong(targetId);
    }

    private long parseLong(String value) {
        return NumberUtils.toLong(StringUtils.trimToEmpty(value), 0L);
    }
}
