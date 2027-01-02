package com.rivers.im.service.impl;

import com.rivers.core.proto.ProtoBeanMapper;
import com.rivers.core.proto.ProtoCopyOptions;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.im.entity.TimerGroup;
import com.rivers.im.entity.TimerGroupMember;
import com.rivers.im.mapper.TimerGroupMapper;
import com.rivers.im.mapper.TimerGroupMemberMapper;
import com.rivers.im.service.IGroupService;
import com.rivers.im.record.UserProfile;
import com.rivers.im.support.UserProfileDirectory;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.proto.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.List;
import static com.rivers.core.util.DateTimeUtils.formatDateTime;
import static com.rivers.core.util.ValueUtils.defaultString;

@Service
@Slf4j
public class GroupServiceImpl implements IGroupService {

    private final TimerGroupMapper timerGroupMapper;

    private final TimerGroupMemberMapper timerGroupMemberMapper;

    private final UserProfileDirectory userProfileDirectory;

    public GroupServiceImpl(TimerGroupMapper timerGroupMapper, TimerGroupMemberMapper timerGroupMemberMapper,
                            UserProfileDirectory userProfileDirectory) {
        this.timerGroupMapper = timerGroupMapper;
        this.timerGroupMemberMapper = timerGroupMemberMapper;
        this.userProfileDirectory = userProfileDirectory;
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
                                        .map(GroupServiceImpl::toGroupDetailRes)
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
        int currentPage = PageUtils.page(groupMembersReq.getCurrentPage());
        int pageSize = PageUtils.size(groupMembersReq.getPageSize());
        // 仅群成员可查看成员列表，防止枚举任意群成员
        return timerGroupMemberMapper.selectByGroupIdAndUserId(groupId, requesterId)
                .flatMap(member -> loadGroupMembers(groupId, currentPage, pageSize))
                .switchIfEmpty(Mono.defer(() -> Mono.just(ResultVO.fail("无权查看该群成员"))))
                .onErrorResume(e -> {
                    log.error("❌ [Group] 获取群成员失败: groupId={}, requester={}", groupId, requesterId, e);
                    return Mono.just(ResultVO.fail("获取群成员失败"));
                });
    }

    private Mono<ResultVO<GroupMembersRes>> loadGroupMembers(long groupId, int currentPage,
                                                             int pageSize) {
        return timerGroupMemberMapper.selectPage(LambdaQuery.of(TimerGroupMember.class)
                        .eq(TimerGroupMember::getGroupId, groupId)
                        .orderByDesc(TimerGroupMember::getRole)
                        .orderByAsc(TimerGroupMember::getJoinedAt), currentPage, pageSize)
                .flatMap(page -> {
                    List<TimerGroupMember> members = page.records();
                    long total = page.total();
                    if (CollectionUtils.isEmpty(members)) {
                        return Mono.just(ResultVO.ok(GroupMembersRes.newBuilder()
                                .setTotal(total)
                                .build()));
                    }
                    List<String> userIds = members.stream()
                            .map(TimerGroupMember::getUserId)
                            .distinct()
                            .toList();
                    return userProfileDirectory.load(userIds)
                            .map(userMap -> {
                                List<GroupMemberDetailRes> list = members.stream()
                                        .map(m -> toGroupMemberDetailRes(m, userMap.get(m.getUserId())))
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
                        .map(GroupServiceImpl::toGroupDetailRes)
                        .map(ResultVO::ok)
                        .switchIfEmpty(Mono.just(ResultVO.fail("群组不存在"))))
                .switchIfEmpty(Mono.defer(() -> Mono.just(ResultVO.fail("无权查看该群信息"))))
                .onErrorResume(e -> {
                    log.error("❌ [Group] 获取群信息失败: groupId={}, requester={}", groupId, requesterId, e);
                    return Mono.just(ResultVO.fail("获取群信息失败"));
                });
    }
    private static GroupDetailRes toGroupDetailRes(TimerGroup group) {
        return ProtoBeanMapper.copy(group, GroupDetailRes.newBuilder(), ProtoCopyOptions.DATE_TIME)
                .setGroupId(group.getId() == null ? 0L : group.getId())
                .setGroupName(defaultString(group.getName()))
                .setGroupAvatar(defaultString(group.getAvatar()))
                .setGroupDesc(defaultString(group.getDescription()))
                .build();
    }

    private static GroupMemberDetailRes toGroupMemberDetailRes(TimerGroupMember member, UserProfile user) {
        return ProtoBeanMapper.copy(member, GroupMemberDetailRes.newBuilder())
                .setUsername(user != null ? defaultString(user.username()) : "未知")
                .setUserAvatar(user != null ? defaultString(user.avatar()) : "")
                .setJoinAt(formatDateTime(member.getJoinedAt()))
                .build();
    }
}
