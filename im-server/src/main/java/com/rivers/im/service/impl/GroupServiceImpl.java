package com.rivers.im.service.impl;

import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.im.entity.TimerGroupMember;
import com.rivers.im.entity.TimerUser;
import com.rivers.im.mapper.TimerGroupMapper;
import com.rivers.im.mapper.TimerGroupMemberMapper;
import com.rivers.im.mapper.TimerUserMapper;
import com.rivers.im.service.IGroupService;
import com.rivers.proto.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
public class GroupServiceImpl implements IGroupService {

    private static final String YYYY_MM_DD_HH_MM_SS = "yyyy-MM-dd HH:mm:ss";

    private final TimerGroupMapper timerGroupMapper;

    private final TimerGroupMemberMapper timerGroupMemberMapper;

    private final TimerUserMapper timerUserMapper;

    public GroupServiceImpl(TimerGroupMapper timerGroupMapper, TimerGroupMemberMapper timerGroupMemberMapper,
                            TimerUserMapper timerUserMapper) {
        this.timerGroupMapper = timerGroupMapper;
        this.timerGroupMemberMapper = timerGroupMemberMapper;
        this.timerUserMapper = timerUserMapper;
    }

    @Override
    public Mono<ResultVO<MyGroupsRes>> getMyGroups(MyGroupsReq myGroupsReq) {
        LoginUser loginUser = myGroupsReq.getLoginUser();
        if (loginUser == null || loginUser.getUserId().isBlank()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        String userId = loginUser.getUserId();
        return timerGroupMemberMapper.selectGroupIdsByUserId(userId)
                .collectList()
                .flatMap(i -> {
                    if (CollectionUtils.isEmpty(i)) {
                        return Mono.just(ResultVO.ok(MyGroupsRes.newBuilder().build()));
                    }
                    return timerGroupMapper.selectByIds(i)
                            .collectList()
                            .map(j -> {
                                List<GroupDetailRes> list = j.stream()
                                        .map(g ->
                                                GroupDetailRes.newBuilder()
                                                        .setGroupId(g.getId())
                                                        .setGroupName(g.getName())
                                                        .setGroupAvatar(g.getAvatar())
                                                        .setGroupDesc(g.getDescription())
                                                        .setAnnouncement(g.getAnnouncement())
                                                        .setCreateTime(DateTimeFormatter
                                                                .ofPattern(YYYY_MM_DD_HH_MM_SS)
                                                                .format(g.getCreateTime()))
                                                        .build())
                                        .toList();
                                return MyGroupsRes.newBuilder()
                                        .addAllGroups(list)
                                        .build();
                            })
                            .map(ResultVO::ok);
                })
                .onErrorResume(e -> {
                    log.error("❌ [Group] 获取我的群组失败: userId={}", userId, e);
                    return Mono.just(ResultVO.fail("获取群组列表失败"));
                });
    }

    @Override
    public Mono<ResultVO<GroupMembersRes>> getGroupMembers(GroupMembersReq groupMembersReq,
                                                           String requesterId) {
        long groupId = groupMembersReq.getGroupId();
        if (requesterId == null || requesterId.isBlank()) {
            return Mono.just(ResultVO.fail("缺少登录身份"));
        }
        int pageSize = PageUtils.size(groupMembersReq.getPageSize());
        long offset = PageUtils.offset(groupMembersReq.getCurrentPage(), pageSize);
        // 仅群成员可查看成员列表，防止枚举任意群成员
        return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, requesterId)
                .flatMap(member -> loadGroupMembers(groupId, pageSize, offset))
                .switchIfEmpty(Mono.defer(() -> Mono.just(ResultVO.fail("无权查看该群成员"))))
                .onErrorResume(e -> {
                    log.error("❌ [Group] 获取群成员失败: groupId={}, requester={}", groupId, requesterId, e);
                    return Mono.just(ResultVO.fail("获取群成员失败"));
                });
    }

    private Mono<ResultVO<GroupMembersRes>> loadGroupMembers(long groupId, int pageSize,
                                                             long offset) {
        return Mono.zip(
                        timerGroupMemberMapper.selectByGroupIdPage(groupId, pageSize, offset)
                                .collectList(),
                        timerGroupMemberMapper.countByGroupId(groupId))
                .flatMap(tuple -> {
                    List<TimerGroupMember> members = tuple.getT1();
                    long total = tuple.getT2();
                    if (CollectionUtils.isEmpty(members)) {
                        return Mono.just(ResultVO.ok(GroupMembersRes.newBuilder()
                                .setTotal(total)
                                .build()));
                    }
                    List<String> userIds = members.stream()
                            .map(TimerGroupMember::getUserId)
                            .distinct()
                            .toList();
                    return timerUserMapper.selectByUserIds(userIds)
                            .collectList()
                            .map(u -> {
                                Map<String, TimerUser> userMap = u.stream()
                                        .collect(Collectors.toMap(
                                                TimerUser::getUserId,
                                                v -> v, (o, _) -> o));
                                List<GroupMemberDetailRes> list = members.stream()
                                        .map(m -> {
                                            TimerUser user = userMap.get(m.getUserId());
                                            return GroupMemberDetailRes.newBuilder()
                                                    .setGroupId(m.getGroupId())
                                                    .setUserId(m.getUserId())
                                                    .setUsername(user != null ? user.getUsername() : "未知")
                                                    .setUserAvatar(user != null ? user.getAvatar() : "")
                                                    .setRole(m.getRole())
                                                    .setJoinAt(DateTimeFormatter
                                                            .ofPattern(YYYY_MM_DD_HH_MM_SS)
                                                            .format(m.getJoinedAt()))
                                                    .build();
                                        })
                                        .toList();
                                return GroupMembersRes.newBuilder()
                                        .addAllGroupMembers(list)
                                        .setTotal(total)
                                        .build();
                            })
                            .map(ResultVO::ok);
                });
    }

    @Override
    public Mono<ResultVO<GroupDetailRes>> getGroupDetail(GroupDetailReq groupDetailReq) {
        long groupId = groupDetailReq.getGroupId();
        String requesterId = groupDetailReq.getLoginUser().getUserId().trim();
        if (requesterId.isBlank()) {
            return Mono.just(ResultVO.fail("缺少登录身份"));
        }
        // 仅群成员可查看群详情，防止探测任意群信息
        return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, requesterId)
                .flatMap(member -> timerGroupMapper.findById(groupId)
                        .map(i ->
                                GroupDetailRes.newBuilder()
                                        .setGroupId(i.getId())
                                        .setGroupName(i.getName())
                                        .setGroupAvatar(i.getAvatar())
                                        .setGroupDesc(i.getDescription())
                                        .setAnnouncement(i.getAnnouncement())
                                        .setCreateTime(DateTimeFormatter
                                                .ofPattern(YYYY_MM_DD_HH_MM_SS)
                                                .format(i.getCreateTime()))
                                        .build())
                        .map(ResultVO::ok)
                        .switchIfEmpty(Mono.just(ResultVO.fail("群组不存在"))))
                .switchIfEmpty(Mono.defer(() -> Mono.just(ResultVO.fail("无权查看该群信息"))))
                .onErrorResume(e -> {
                    log.error("❌ [Group] 获取群信息失败: groupId={}, requester={}", groupId, requesterId, e);
                    return Mono.just(ResultVO.fail("获取群信息失败"));
                });
    }
}
