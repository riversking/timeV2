package com.rivers.im.service.impl;

import com.rivers.core.util.DateTimeUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.im.entity.TimerMessage;
import com.rivers.im.mapper.TimerGroupMemberMapper;
import com.rivers.im.mapper.TimerMessageMapper;
import com.rivers.im.service.IChatHistoryService;
import com.rivers.proto.ChatHistoryItem;
import com.rivers.proto.GetChatHistoryReq;
import com.rivers.proto.GetChatHistoryRes;
import com.rivers.proto.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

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

    private final TimerMessageMapper timerMessageMapper;
    private final TimerGroupMemberMapper timerGroupMemberMapper;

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
            return loadPage(me, pageSize,
                    timerMessageMapper.selectPrivateHistory(me, targetId, beforeId, pageSize + 1));
        }
        if (TYPE_GROUP.equals(chatType)) {
            long groupId;
            try {
                groupId = Long.parseLong(targetId);
            } catch (NumberFormatException e) {
                return Mono.just(ResultVO.fail("群组ID不合法"));
            }
            // 仅群成员可查看群历史
            return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, me)
                    .flatMap(member -> loadPage(me, pageSize,
                            timerMessageMapper.selectGroupHistory(groupId, beforeId, pageSize + 1)))
                    .switchIfEmpty(Mono.just(ResultVO.fail(403, "无权查看该群消息")))
                    .onErrorResume(e -> {
                        log.error("获取群聊历史失败: groupId={}, userId={}", groupId, me, e);
                        return Mono.just(ResultVO.fail("获取聊天记录失败"));
                    });
        }
        return Mono.just(ResultVO.fail("chatType 仅支持 private/group"));
    }

    private Mono<ResultVO<GetChatHistoryRes>> loadPage(String me, int pageSize, Flux<TimerMessage> rows) {
        return rows.collectList()
                .map(list -> {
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

    private static ChatHistoryItem toItem(TimerMessage message) {
        return ChatHistoryItem.newBuilder()
                .setId(message.getId() == null ? 0L : message.getId())
                .setFromUserId(StringUtils.defaultString(message.getFromUserId()))
                .setToUserId(StringUtils.defaultString(message.getToUserId()))
                .setGroupId(message.getGroupId() == null ? 0L : message.getGroupId())
                .setContent(StringUtils.defaultString(message.getContent()))
                .setMessageType(message.getMessageType() == null ? 0 : message.getMessageType())
                .setSentTime(DateTimeUtils.formatDateTime(message.getSentTime()))
                .build();
    }

    private static int clampPageSize(int pageSize) {
        if (pageSize <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}