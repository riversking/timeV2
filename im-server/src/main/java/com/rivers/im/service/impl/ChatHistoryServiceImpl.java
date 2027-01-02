package com.rivers.im.service.impl;

import com.rivers.core.vo.ResultVO;
import com.rivers.im.entity.TimerMessage;
import com.rivers.im.mapper.TimerGroupMemberMapper;
import com.rivers.im.mapper.TimerMessageMapper;
import com.rivers.im.service.IChatHistoryService;
import com.rivers.im.service.IChatReadService;
import com.rivers.core.proto.ProtoBeanMapper;
import com.rivers.core.proto.ProtoCopyOptions;
import com.rivers.proto.ChatHistoryItem;
import com.rivers.proto.GetChatHistoryReq;
import com.rivers.proto.GetChatHistoryRes;
import com.rivers.proto.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
@NullMarked
public class ChatHistoryServiceImpl implements IChatHistoryService {

    private static final String TYPE_PRIVATE = "private";
    private static final String TYPE_GROUP = "group";
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;
    private static final String CLEAR_KEY_PREFIX = "chat:cleared:";

    private final TimerMessageMapper timerMessageMapper;
    private final TimerGroupMemberMapper timerGroupMemberMapper;
    private final ReactiveStringRedisTemplate redisTemplate;
    private final IChatReadService chatReadService;

    @Override
    public Mono<ResultVO<GetChatHistoryRes>> getChatHistory(GetChatHistoryReq req) {
        LoginUser loginUser = req.getLoginUser();
        if (loginUser == null || loginUser.getUserId().isBlank()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        String me = loginUser.getUserId();
        int pageSize = clampPageSize(req.getPageSize());
        long beforeId = Math.max(req.getBeforeId(), 0L);
        String chatType = req.getChatType();
        String targetId = StringUtils.trimToEmpty(req.getTargetId());

        if (TYPE_PRIVATE.equals(chatType)) {
            if (targetId.isEmpty() || targetId.equals(me)) {
                return Mono.just(ResultVO.fail("会话对象不合法"));
            }
            return clearMarker(chatClearKey(me, chatType, targetId))
                    .flatMap(clearedAt -> loadPage(me, pageSize,
                            timerMessageMapper.selectPrivateHistory(me, targetId, beforeId, pageSize + 1),
                            clearedAt));
        }
        if (TYPE_GROUP.equals(chatType)) {
            long groupId = parseGroupId(targetId);
            if (groupId <= 0) {
                return Mono.just(ResultVO.fail("群组ID不合法"));
            }
            // 仅群成员可查看群历史
            return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, me)
                    .flatMap(member -> clearMarker(chatClearKey(me, chatType, targetId))
                            .flatMap(clearedAt -> loadPage(me, pageSize,
                                    timerMessageMapper.selectGroupHistory(groupId, beforeId, pageSize + 1),
                                    clearedAt)))
                    .switchIfEmpty(Mono.just(ResultVO.fail(403, "无权查看该群消息")))
                    .onErrorResume(e -> {
                        log.error("获取群聊历史失败: groupId={}, userId={}", groupId, me, e);
                        return Mono.just(ResultVO.fail("获取聊天记录失败"));
                    });
        }
        return Mono.just(ResultVO.fail("chatType 仅支持 private/group"));
    }

    @Override
    public Mono<ResultVO<Void>> clearChatHistory(GetChatHistoryReq req) {
        LoginUser loginUser = req.getLoginUser();
        if (loginUser == null || loginUser.getUserId().isBlank()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        String me = loginUser.getUserId();
        String chatType = req.getChatType();
        String targetId = StringUtils.trimToEmpty(req.getTargetId());
        if (TYPE_PRIVATE.equals(chatType)) {
            if (targetId.isEmpty() || targetId.equals(me)) {
                return Mono.just(ResultVO.fail("会话对象不合法"));
            }
            return saveClearMarker(me, chatType, targetId)
                    .flatMap(ok -> chatReadService.markRead(me, chatType, targetId).thenReturn(ok));
        }
        if (TYPE_GROUP.equals(chatType)) {
            long groupId = parseGroupId(targetId);
            if (groupId <= 0) {
                return Mono.just(ResultVO.fail("群组ID不合法"));
            }
            return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, me)
                    .flatMap(member -> saveClearMarker(me, chatType, targetId)
                            .flatMap(ok -> chatReadService.markRead(me, chatType, targetId).thenReturn(ok)))
                    .switchIfEmpty(Mono.just(ResultVO.fail(403, "无权操作该群聊")))
                    .onErrorResume(e -> {
                        log.error("删除群聊记录失败: groupId={}, userId={}", groupId, me, e);
                        return Mono.just(ResultVO.fail("删除聊天记录失败"));
                    });
        }
        return Mono.just(ResultVO.fail("chatType 仅支持 private/group"));
    }

    private Mono<ResultVO<Void>> saveClearMarker(String me, String chatType, String targetId) {
        return redisTemplate.opsForValue()
                .set(chatClearKey(me, chatType, targetId), String.valueOf(System.currentTimeMillis()))
                .thenReturn(ResultVO.<Void>ok())
                .onErrorResume(e -> {
                    log.error("删除聊天记录失败: userId={}, chatType={}, targetId={}", me, chatType, targetId, e);
                    return Mono.just(ResultVO.fail("删除聊天记录失败"));
                });
    }

    private Mono<ResultVO<GetChatHistoryRes>> loadPage(String me, int pageSize,
                                                       Flux<TimerMessage> rows, long clearedAt) {
        return rows.collectList()
                .map(rawList -> {
                    List<TimerMessage> list = clearedAt > 0
                            ? rawList.stream().filter(item -> visibleAfterClear(item, clearedAt)).toList()
                            : rawList;
                    boolean hasMore = list.size() > pageSize;
                    List<TimerMessage> page = hasMore ? list.subList(0, pageSize) : list;
                    GetChatHistoryRes.Builder builder = GetChatHistoryRes.newBuilder().setHasMore(hasMore);
                    // 查询按 id 倒序，返回给前端按时间正序
                    for (int i = page.size() - 1; i >= 0; i--) {
                        builder.addMessages(toItem(page.get(i)));
                    }
                    return ResultVO.ok(builder.build());
                })
                .onErrorResume(e -> {
                    log.error("查询聊天历史失败: userId={}", me, e);
                    return Mono.just(ResultVO.fail("获取聊天记录失败"));
                });
    }

    private Mono<Long> clearMarker(String key) {
        return redisTemplate.opsForValue().get(key)
                .map(this::parseTimestamp)
                .defaultIfEmpty(0L)
                .onErrorResume(e -> {
                    log.warn("读取聊天清理标记失败: key={}", key, e);
                    return Mono.just(0L);
                });
    }

    private static boolean visibleAfterClear(TimerMessage message, long clearedAt) {
        if (message.getSentTime() == null) {
            return false;
        }
        long sentAt = message.getSentTime()
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli();
        return sentAt > clearedAt;
    }

    private static String chatClearKey(String me, String chatType, String targetId) {
        return CLEAR_KEY_PREFIX + me + ":" + chatType + ":" + targetId;
    }

    private static long parseGroupId(String targetId) {
        if (!StringUtils.isNumeric(targetId) || targetId.length() > 18) {
            return -1;
        }
        return Long.parseLong(targetId);
    }

    private long parseTimestamp(String value) {
        if (value.isEmpty() || value.length() > 18 || !StringUtils.isNumeric(value)) {
            return 0L;
        }
        return Long.parseLong(value);
    }

    private static ChatHistoryItem toItem(TimerMessage message) {
        return ProtoBeanMapper.copy(message, ChatHistoryItem.newBuilder(), ProtoCopyOptions.DATE_TIME).build();
    }

    private static int clampPageSize(int pageSize) {
        if (pageSize <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}
