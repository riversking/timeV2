package com.rivers.im.router.handler;

import com.rivers.im.entity.TimerGroup;
import com.rivers.im.entity.TimerGroupMember;
import com.rivers.im.mapper.TimerGroupMapper;
import com.rivers.im.mapper.TimerGroupMemberMapper;
import com.rivers.im.router.TopicHandler;
import com.rivers.im.service.IWebSocketPushService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.stream.Collectors;

/**
 * group topic handler
 */
@Component
@Slf4j
@NullMarked
@RequiredArgsConstructor
public class GroupTopicHandler implements TopicHandler {

    private static final String ACTION = "action";
    private static final String GROUP_NOTIFY = "notification";
    private static final byte ROLE_MEMBER = 1;
    private static final byte ROLE_ADMIN = 2;
    private static final byte ROLE_OWNER = 3;
    private static final int DEFAULT_MAX_MEMBERS = 200;
    private static final String GROUP_ID = "groupId";
    private static final String USER_IDS = "userIds";
    private static final String GROUP_ANNOUNCE = "group_announce";
    private static final String GROUP_INVITE = "group_invite";
    private static final String GROUP_KICK = "group_kick";
    private static final String GROUP_DISMISS = "group_dismiss";
    private static final String NO_GROUP_ID = "缺少群组ID";
    private static final String GROUP_LEAVE = "group_leave";
    private static final String GROUP_CREATE = "group_create";
    private static final String GROUP_CREATED = "group_created";
    private static final String GROUP_LEFT = "group_left";
    private static final String GROUP_DISMISSED = "group_dismissed";
    private static final String KICKED_FROM_GROUP = "kicked_from_group";
    private static final String MEMBERS_INVITED = "members_invited";
    private static final String OP_CREATE = "create";
    private static final String OP_LEAVE = "leave";
    private static final String OP_DISMISS = "dismiss";
    private static final String OP_KICK = "kick";
    private static final String OP_INVITE = "invite";
    private static final String OP_ANNOUNCE = "announce";

    private final TimerGroupMapper timerGroupMapper;
    private final TimerGroupMemberMapper timerGroupMemberMapper;
    private final IWebSocketPushService webSocketPushService;
    private final ObjectMapper objectMapper;
    private final TransactionalOperator txOperator;


    @Override
    public String getTopic() {
        return "group";
    }

    @Override
    public Mono<Void> handleInbound(String userId, String connId, JsonNode payload) {
        String action = payload.path(ACTION).asString("");
        return switch (action) {
            case OP_CREATE -> handleCreate(userId, payload);
            case OP_LEAVE -> handleLeave(userId, payload);
            case OP_DISMISS -> handleDismiss(userId, payload);
            case OP_KICK -> handleKick(userId, payload);
            case OP_INVITE -> handleInvite(userId, payload);
            case OP_ANNOUNCE -> handleAnnounce(userId, payload);
            default -> {
                log.warn("👥 [Group] 未知操作: action={}, userId={}", action, userId);
                yield Mono.empty();
            }
        };
    }


    /**
     * 创建群组（静默模式）
     * 拉入选中的好友但不通知他们 —— 首条消息发出后好友才能看到群。
     * 群 + 成员同事务：成员写入失败则群也不落库，避免孤儿群。
     */
    private Mono<Void> handleCreate(String userId, JsonNode payload) {
        String name = payload.path("name").asString("");
        if (name.isEmpty()) {
            log.warn("👥 [Group] 群名称为空: userId={}", userId);
            return sendResult(userId, GROUP_CREATE, false, "群名称不能为空");
        }
        String description = payload.path("description").asString("");
        String avatar = payload.path("avatar").asString("");
        JsonNode userIdsNode = payload.path(USER_IDS);
        TimerGroup group = new TimerGroup();
        group.setName(name);
        group.setAvatar(avatar);
        group.setDescription(description);
        group.setMaxMembers(DEFAULT_MAX_MEMBERS);
        group.setCreateUser(userId);
        group.setUpdateUser(userId);
        return txOperator.transactional(
                        timerGroupMapper.save(group)
                                .flatMap(savedGroup -> {
                                    TimerGroupMember owner = newMember(savedGroup.getId(), userId, ROLE_OWNER, userId);
                                    return extractUserIds(userIdsNode, userId)
                                            .map(id -> newMember(savedGroup.getId(), id, ROLE_MEMBER, userId))
                                            .collectList()
                                            .flatMap(friends -> {
                                                friends.addFirst(owner);
                                                return timerGroupMemberMapper.saveAll(friends)
                                                        .then(Mono.just(savedGroup));
                                            });
                                }))
                .flatMap(savedGroup -> extractUserIds(userIdsNode, userId)
                        .collectList()
                        .flatMap(memberIds -> pushToUser(userId, GROUP_CREATED,
                                objectMapper.createObjectNode()
                                        .put(GROUP_ID, savedGroup.getId())
                                        .put("name", savedGroup.getName())
                                        .put("avatar", savedGroup.getAvatar() != null ?
                                                savedGroup.getAvatar() : "")
                                        .put("description", savedGroup.getDescription() != null ?
                                                savedGroup.getDescription() : "")
                                        .set("members", objectMapper.valueToTree(memberIds)))))
                .then(sendResult(userId, GROUP_CREATE, true, "群组创建成功"))
                .doOnSuccess(v -> log.info("👥 [Group] 群组创建成功(静默): name={}, creator={}", name, userId))
                .onErrorResume(e -> {
                    log.error("❌ [Group] 创建群组失败: userId={}", userId, e);
                    return sendResult(userId, GROUP_CREATE, false, "创建群组失败");
                });
    }

    /**
     * 退出群组 —— 群主不能直接退出，需先转让或解散
     */
    private Mono<Void> handleLeave(String userId, JsonNode payload) {
        long groupId = payload.path(GROUP_ID).asLong(0);
        if (groupId == 0) {
            log.warn("👥 [Group] 退出群组缺少 groupId: userId={}", userId);
            return sendResult(userId, GROUP_LEAVE, false, NO_GROUP_ID);
        }
        return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, userId)
                .flatMap(member -> {
                    if (member.getRole() == ROLE_OWNER) {
                        log.warn("👥 [Group] 群主不能直接退出: userId={}, groupId={}", userId, groupId);
                        return sendResult(userId, GROUP_LEAVE, false,
                                "群主不能直接退出，请先转让或解散群组");
                    }
                    return timerGroupMemberMapper.deleteMember(groupId, userId, userId)
                            .then(pushToUser(userId, GROUP_LEFT, buildSimplePayload(groupId)))
                            .then(sendResult(userId, GROUP_LEAVE, true, "已退出群组"));
                })
                .onErrorResume(e -> {
                    log.error("❌ [Group] 退出群组失败: userId={}, groupId={}", userId, groupId, e);
                    return sendResult(userId, GROUP_LEAVE, false, "退出群组失败");
                });
    }

    /**
     * 解散群组 —— 先取成员快照，事务内删成员 + 软删群，提交后推送
     */
    private Mono<Void> handleDismiss(String userId, JsonNode payload) {
        long groupId = payload.path(GROUP_ID).asLong(0);
        if (groupId == 0) {
            log.warn("👥 [Group] 解散群组缺少 groupId: userId={}", userId);
            return sendResult(userId, GROUP_DISMISS, false, NO_GROUP_ID);
        }
        return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, userId)
                .flatMap(member -> {
                    if (member.getRole() != ROLE_OWNER) {
                        log.warn("👥 [Group] 非群主不能解散: userId={}, groupId={}", userId, groupId);
                        return sendResult(userId, GROUP_DISMISS, false, "只有群主可以解散群组");
                    }
                    ObjectNode notifyData = buildSimplePayload(groupId);
                    return timerGroupMemberMapper.selectByGroupId(groupId)
                            .map(TimerGroupMember::getUserId)
                            .collectList()
                            .flatMap(memberIds ->
                                    deleteAndSoftDelete(groupId, userId)
                                            .then(pushToUserIds(Flux.fromIterable(memberIds),
                                                    notifyData))
                                            .then(sendResult(userId, GROUP_DISMISS, true, "群组已解散")));
                })
                .onErrorResume(e -> {
                    log.error("❌ [Group] 解散群组失败: userId={}, groupId={}", userId, groupId, e);
                    return sendResult(userId, GROUP_DISMISS, false, "解散群组失败");
                });
    }

    /**
     * 删空成员 + 软删群，同一事务：中途失败全部回滚，不会出现"群活着但成员为空"。
     */
    private Mono<Void> deleteAndSoftDelete(long groupId, String operator) {
        return timerGroupMemberMapper.deleteAllMembers(groupId, operator)
                .then(timerGroupMapper.findById(groupId)
                        .flatMap(g -> {
                            g.setIsDeleted(1);
                            g.setUpdateUser(operator);
                            return timerGroupMapper.save(g).then();
                        }))
                .as(txOperator::transactional);
    }

    /**
     * 踢人
     */
    private Mono<Void> handleKick(String userId, JsonNode payload) {
        long groupId = payload.path(GROUP_ID).asLong(0);
        String targetUserId = payload.path("targetUserId").asString("");
        if (groupId == 0 || targetUserId.isEmpty()) {
            log.warn("👥 [Group] 踢人参数不全: userId={}", userId);
            return sendResult(userId, GROUP_KICK, false, "参数不全");
        }
        if (targetUserId.equals(userId)) {
            log.warn("👥 [Group] 不能踢自己: userId={}", userId);
            return sendResult(userId, GROUP_KICK, false, "不能踢自己");
        }
        return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, userId)
                .flatMap(operator -> {
                    if (operator.getRole() < ROLE_ADMIN) {
                        log.warn("👥 [Group] 无权限踢人: userId={}, role={}", userId, operator.getRole());
                        return sendResult(userId, GROUP_KICK, false, "无权限踢人");
                    }
                    return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, targetUserId)
                            .flatMap(target -> {
                                if (target.getRole() >= operator.getRole()) {
                                    log.warn("👥 [Group] 不能踢同级或更高权限: op={}, target={}",
                                            userId, targetUserId);
                                    return sendResult(userId, GROUP_KICK, false,
                                            "不能踢出同级或更高权限成员");
                                }
                                return timerGroupMemberMapper.deleteMember(groupId, targetUserId, userId)
                                        .then(pushToUser(targetUserId, KICKED_FROM_GROUP,
                                                buildSimplePayload(groupId)))
                                        .then(sendResult(userId, GROUP_KICK, true, "已踢出成员"));
                            });
                })
                .onErrorResume(e -> {
                    log.error("❌ [Group] 踢人失败: userId={}, groupId={}", userId, groupId, e);
                    return sendResult(userId, GROUP_KICK, false, "踢人失败");
                });
    }

    /**
     * 邀请 —— upsert 幂等：活跃成员跳过；软删成员（退出/被踢）复活；整批同事务
     */
    private Mono<Void> handleInvite(String userId, JsonNode payload) {
        long groupId = payload.path(GROUP_ID).asLong(0);
        JsonNode userIdsNode = payload.path(USER_IDS);
        if (groupId == 0 || !userIdsNode.isArray() || userIdsNode.isEmpty()) {
            log.warn("👥 [Group] 邀请参数不全: userId={}", userId);
            return sendResult(userId, GROUP_INVITE, false, "参数不全");
        }
        return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, userId)
                .flatMap(member -> timerGroupMemberMapper.selectMembersCount(groupId)
                        .flatMap(count -> timerGroupMapper.findById(groupId)
                                .flatMap(group -> {
                                    Integer maxMembers = group.getMaxMembers();
                                    if (maxMembers == null || maxMembers <= 0) {
                                        return sendResult(userId, GROUP_INVITE, false, "群组人数上限未配置");
                                    }
                                    int remaining = maxMembers - count;
                                    if (remaining <= 0) {
                                        return sendResult(userId, GROUP_INVITE, false, "群成员已达上限");
                                    }
                                    // 一次性取活跃成员集合，避免逐个 select（N+1）
                                    return timerGroupMemberMapper.selectByGroupId(groupId)
                                            .map(TimerGroupMember::getUserId)
                                            .collect(Collectors.toSet())
                                            .flatMap(existing -> extractUserIds(userIdsNode, null)
                                                    .filter(targetUserId -> !existing.contains(targetUserId))
                                                    .take(remaining)
                                                    .concatMap(targetUserId ->
                                                            timerGroupMemberMapper
                                                                    .upsertMember(groupId, targetUserId,
                                                                            (int) ROLE_MEMBER, null, userId, userId)
                                                                    .thenReturn(targetUserId))
                                                    .collectList()
                                                    .as(txOperator::transactional)
                                                    .flatMap(joined -> {
                                                        if (joined.isEmpty()) {
                                                            return sendResult(userId, GROUP_INVITE,
                                                                    false, "所选用户已在群中");
                                                        }
                                                        return pushToUser(userId, MEMBERS_INVITED,
                                                                objectMapper.createObjectNode()
                                                                        .put(GROUP_ID, groupId)
                                                                        .set(USER_IDS,
                                                                                objectMapper.valueToTree(joined)))
                                                                .then(sendResult(userId, GROUP_INVITE,
                                                                        true, "邀请已发送"));
                                                    }));
                                })))
                .onErrorResume(e -> {
                    log.error("❌ [Group] 邀请失败: userId={}, groupId={}", userId, groupId, e);
                    return sendResult(userId, GROUP_INVITE, false, "邀请失败");
                });
    }

    /**
     * 公告
     */
    private Mono<Void> handleAnnounce(String userId, JsonNode payload) {
        long groupId = payload.path(GROUP_ID).asLong(0);
        String announcement = payload.path("announcement").asString("");
        if (groupId == 0) {
            log.warn("👥 [Group] 发布公告缺少 groupId: userId={}", userId);
            return sendResult(userId, GROUP_ANNOUNCE, false, NO_GROUP_ID);
        }
        return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, userId)
                .flatMap(member -> {
                    if (member.getRole() < ROLE_ADMIN) {
                        log.warn("👥 [Group] 无权限发公告: userId={}, role={}", userId, member.getRole());
                        return sendResult(userId, GROUP_ANNOUNCE, false, "无权限发布公告");
                    }
                    return timerGroupMapper.updateAnnouncement(groupId, announcement, userId)
                            .then(pushToGroup(groupId,
                                    objectMapper.createObjectNode()
                                            .put(GROUP_ID, groupId)
                                            .put("announcement", announcement)))
                            .then(sendResult(userId, GROUP_ANNOUNCE, true, "公告已发布"));
                })
                .onErrorResume(e -> {
                    log.error("❌ [Group] 发布公告失败: userId={}, groupId={}", userId, groupId, e);
                    return sendResult(userId, GROUP_ANNOUNCE, false, "发布公告失败");
                });
    }

    // ==================== 推送辅助方法 ====================
    private Flux<String> extractUserIds(JsonNode node, @Nullable String excludeUserId) {
        if (!node.isArray()) {
            return Flux.empty();
        }
        ArrayNode arr = (ArrayNode) node;
        return Flux.fromIterable(arr)
                .map(n -> n.asString(""))
                .filter(id -> !id.isEmpty())
                .filter(id -> !id.equals(excludeUserId))
                .distinct();
    }

    private Mono<Void> pushToUser(String userId, String action, ObjectNode data) {
        data.put(ACTION, action)
                .put("ts", System.currentTimeMillis());
        return webSocketPushService.pushToUser(userId, GROUP_NOTIFY, data)
                .doOnSuccess(v -> log.debug("👥 [Group] 推送: to={}, action={}", userId, action))
                .onErrorResume(e -> {
                    log.error("📭 pushToUser 用户离线: to={}, action={}", userId, action, e);
                    return Mono.empty();
                });
    }

    private Mono<Void> pushToGroup(long groupId, ObjectNode data) {
        data.put(ACTION, GROUP_ANNOUNCE).put("ts", System.currentTimeMillis());
        return timerGroupMemberMapper.selectByGroupId(groupId)
                .flatMap(member ->
                        webSocketPushService.pushToUser(member.getUserId(), GROUP_NOTIFY, data)
                                .onErrorResume(e -> Mono.empty()))
                .then();
    }

    /**
     * 按用户列表逐个推送（解散场景：成员已删，无法再按 groupId 查询）
     */
    private Mono<Void> pushToUserIds(Flux<String> userIds, ObjectNode data) {
        data.put(ACTION, GROUP_DISMISSED).put("ts", System.currentTimeMillis());
        return userIds.flatMap(uid ->
                        webSocketPushService.pushToUser(uid, GROUP_NOTIFY, data)
                                .onErrorResume(e -> Mono.empty()))
                .then();
    }

    private ObjectNode buildSimplePayload(long groupId) {
        return objectMapper.createObjectNode().put(GROUP_ID, groupId);
    }

    private TimerGroupMember newMember(long groupId, String userId,
                                       int role, String operator) {
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        TimerGroupMember member = new TimerGroupMember();
        member.setGroupId(groupId);
        member.setUserId(userId);
        member.setRole(role);
        member.setJoinedAt(now);
        member.setCreateUser(operator);
        member.setUpdateUser(operator);
        return member;
    }

    /**
     * 向前端推送操作结果（成功或失败）
     */
    private Mono<Void> sendResult(String userId, String operation, boolean success, String message) {
        ObjectNode data = objectMapper.createObjectNode()
                .put(ACTION, operation + "_result")
                .put("success", success)
                .put("message", message)
                .put("ts", System.currentTimeMillis());
        return webSocketPushService.pushToUser(userId, GROUP_NOTIFY, data)
                .doOnSuccess(v -> log.debug("👥 [Group] 操作结果已推送: to={}, op={}, success={}",
                        userId, operation, success))
                .onErrorResume(e -> {
                    log.warn("⚠️ 推送操作结果失败: to={}, op={}", userId, operation, e);
                    return Mono.empty();
                });
    }
}