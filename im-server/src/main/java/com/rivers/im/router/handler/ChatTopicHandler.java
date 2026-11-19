package com.rivers.im.router.handler;

import com.rivers.im.entity.TimerMessage;
import com.rivers.im.mapper.TimerGroupMemberMapper;
import com.rivers.im.router.TopicHandler;
import com.rivers.im.service.IWebSocketPushService;
import com.rivers.im.util.SnowflakeIdGenerator;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.LocalDateTime;

@Component
@Slf4j
@NullMarked
public class ChatTopicHandler implements TopicHandler {

    private static final String CONTENT = "content";
    private static final String ACTION = "action";
    private static final String NOTIFICATION = "notification";
    private static final String GROUP_PREFIX = "group:";
    private static final String MSG_ID = "msgId";
    private static final int MESSAGE_TYPE_TEXT = 1;
    /** 与 timer_message.content varchar(1000) 对齐 */
    private static final int MAX_CONTENT_LENGTH = 1000;

    private final IWebSocketPushService webSocketPushService;
    private final TimerGroupMemberMapper timerGroupMemberMapper;
    private final R2dbcEntityTemplate entityTemplate;
    private final SnowflakeIdGenerator snowflakeIdGenerator;
    private final ObjectMapper objectMapper;

    public ChatTopicHandler(IWebSocketPushService pushService, TimerGroupMemberMapper timerGroupMemberMapper,
                            R2dbcEntityTemplate entityTemplate, SnowflakeIdGenerator snowflakeIdGenerator,
                            ObjectMapper objectMapper) {
        this.webSocketPushService = pushService;
        this.timerGroupMemberMapper = timerGroupMemberMapper;
        this.entityTemplate = entityTemplate;
        this.snowflakeIdGenerator = snowflakeIdGenerator;
        this.objectMapper = objectMapper;
    }

    @Override
    public String getTopic() {
        return "chat";
    }

    @Override
    public Mono<Void> handleInbound(String userId, String connId, JsonNode payload) {
        if (!payload.has("to") || payload.get("to").isNull()) {
            log.warn("💬 [Chat] 消息缺少接收方: userId={}", userId);
            return sendResult(userId, payload, false, "缺少接收方");
        }
        String to = payload.get("to").asString();
        String content = payload.has(CONTENT) ? payload.get(CONTENT).asString("") : "";
        if (content.isEmpty()) {
            return sendResult(userId, payload, false, "消息内容不能为空");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            return sendResult(userId, payload, false, "消息内容过长（最多" + MAX_CONTENT_LENGTH + "字）");
        }
        if (to.startsWith(GROUP_PREFIX)) {
            return handleGroupChat(userId, to, content, payload);
        }
        return handlePrivateChat(userId, to, content, payload);
    }

    // ======================== 私聊 ========================
    private Mono<Void> handlePrivateChat(String userId, String toUserId, String content, JsonNode payload) {
        long msgId = resolveMsgId(payload);
        log.debug("💬 [Chat] 私聊消息 userId={} -> {}, msgId={}, length={}",
                userId, toUserId, msgId, content.length());
        var chatData = buildChatData(userId, toUserId, "private", null, content, msgId);
        // 先落库再推送：推送失败（离线）不影响消息持久化，接收方上线后可拉取
        return saveMessage(msgId, userId, toUserId, null, content)
                .then(pushAndIgnoreFailure(toUserId, chatData, "私聊"))
                .then(sendResult(userId, payload, true, "发送成功"))
                .onErrorResume(e -> {
                    log.error("❌ [Chat] 私聊消息落库失败: {} -> {}, msgId={}", userId, toUserId, msgId, e);
                    return sendResult(userId, payload, false, "消息保存失败，请重试");
                });
    }

    // ======================== 群聊 ========================
    private Mono<Void> handleGroupChat(String userId, String to, String content, JsonNode payload) {
        long groupId;
        try {
            groupId = Long.parseLong(to.substring(GROUP_PREFIX.length()));
        } catch (NumberFormatException e) {
            return sendResult(userId, payload, false, "群组ID非法");
        }
        long msgId = resolveMsgId(payload);
        log.debug("💬 [Chat] 群聊消息 groupId={}, userId={}, msgId={}, length={}",
                groupId, userId, msgId, content.length());
        var chatData = buildChatData(userId, to, "group", groupId, content, msgId);
        // 仅群成员可发言：非成员不得向群内成员广播消息
        return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, userId)
                .flatMap(member -> saveMessage(msgId, userId, "0", groupId, content)
                        .then(timerGroupMemberMapper.selectByGroupId(groupId)
                                .filter(target -> !target.getUserId().equals(userId))
                                .flatMap(target -> pushAndIgnoreFailure(target.getUserId(), chatData, "群聊"))
                                .then())
                        .then(sendResult(userId, payload, true, "发送成功"))
                        .thenReturn(Boolean.TRUE))
                // Mono<Void> 恒为空流：必须先映射为值再判空，否则群成员也会收到“不在该群组中”
                .switchIfEmpty(Mono.defer(
                        () -> sendResult(userId, payload, false, "不在该群组中").thenReturn(Boolean.FALSE)))
                .then()
                .onErrorResume(e -> {
                    log.error("❌ [Chat] 群聊消息落库失败: groupId={}, userId={}, msgId={}",
                            groupId, userId, msgId, e);
                    return sendResult(userId, payload, false, "消息保存失败，请重试");
                });
    }

    private ObjectNode buildChatData(String userId, String to, String chatType,
                                     Long groupId, String content, long msgId) {
        ObjectNode chatData = objectMapper.createObjectNode()
                .put("from", userId)
                .put("to", to)
                .put(CONTENT, content)
                .put("chatType", chatType)
                .put(MSG_ID, msgId)
                .put("ts", System.currentTimeMillis());
        if (groupId != null) {
            chatData.put("groupId", groupId);
        }
        return chatData;
    }

    /**
     * 消息先落 timer_message（状态/时间等由服务端填充），id 作为对外 msgId 返回给客户端
     */
    private Mono<Void> saveMessage(long msgId, String fromUserId, String toUserId,
                                   Long groupId, String content) {
        LocalDateTime now = LocalDateTime.now();
        TimerMessage message = new TimerMessage();
        message.setId(msgId);
        message.setFromUserId(fromUserId);
        message.setToUserId(toUserId);
        // 表字段均为 NOT NULL：私聊显式写 group_id=0，文件位留空串
        message.setGroupId(groupId == null ? 0L : groupId);
        message.setFileUrl("");
        message.setMessageType(MESSAGE_TYPE_TEXT);
        message.setContent(content);
        message.setReadStatus((byte) 0);
        message.setSentTime(now);
        message.setCreateTime(now);
        message.setCreateUser(fromUserId);
        message.setUpdateUser(fromUserId);
        // 显式雪花 ID 必须走 insert：repository.save 见非空 @Id 会判定为已存在并执行 UPDATE（静默 0 行）
        return entityTemplate.insert(message)
                .doOnSuccess(saved -> log.debug("📝 [Chat] 消息已入库: id={}, to={}, groupId={}",
                        msgId, toUserId, groupId))
                .then();
    }

    /**
     * 实时推送为 best effort：用户离线/推送失败不视为发送失败（消息已落库）
     */
    private Mono<Void> pushAndIgnoreFailure(String toUserId, ObjectNode chatData, String scene) {
        return webSocketPushService.pushToUser(toUserId, "chat", chatData)
                .onErrorResume(e -> {
                    log.debug("📭 [Chat] {}实时推送失败，消息已入库: to={}, err={}",
                            scene, toUserId, e.getMessage());
                    return Mono.empty();
                });
    }

    /**
     * 客户端自带数字 msgId 时沿用（便于重发去重），否则生成雪花 ID 并回填到回执
     */
    private long resolveMsgId(JsonNode payload) {
        if (payload.has(MSG_ID) && !payload.get(MSG_ID).isNull()) {
            try {
                return Long.parseLong(payload.get(MSG_ID).asString());
            } catch (NumberFormatException ignored) {
                // 非数字 msgId 由服务端重新分配
            }
        }
        long msgId = snowflakeIdGenerator.nextId();
        if (payload instanceof ObjectNode node) {
            node.put(MSG_ID, msgId);
        }
        return msgId;
    }

    // ======================== 结果反馈 ========================
    private Mono<Void> sendResult(String userId, JsonNode payload, boolean success, String message) {
        String msgId = payload.has(MSG_ID) ? payload.get(MSG_ID).asString() : "";
        ObjectNode data = objectMapper.createObjectNode()
                .put(ACTION, "chat_send" + "_result")
                .put("success", success)
                .put("message", message)
                .put(MSG_ID, msgId)
                .put("ts", System.currentTimeMillis());
        return webSocketPushService.pushToUser(userId, NOTIFICATION, data)
                .doOnSuccess(v -> log.debug("💬 [Chat] 操作结果已推送: to={}, op={}, success={}",
                        userId, "chat_send", success))
                .onErrorResume(e -> {
                    log.warn("⚠️ 推送操作结果失败: to={}, op={}", userId, "chat_send", e);
                    return Mono.empty();
                });
    }
}