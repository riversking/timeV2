package com.rivers.im.service.impl;

import com.rivers.im.entity.TimerGroupMember;
import com.rivers.im.entity.TimerUser;
import com.rivers.im.mapper.TimerGroupMapper;
import com.rivers.im.mapper.TimerGroupMemberMapper;
import com.rivers.im.mapper.TimerUserMapper;
import com.rivers.proto.GroupMembersReq;
import com.rivers.proto.GroupMembersRes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GroupServiceImplTest {

    private TimerGroupMemberMapper memberMapper;

    private TimerUserMapper userMapper;

    private GroupServiceImpl service;

    @BeforeEach
    void setUp() {
        memberMapper = mock(TimerGroupMemberMapper.class);
        userMapper = mock(TimerUserMapper.class);
        service = new GroupServiceImpl(mock(TimerGroupMapper.class), memberMapper, userMapper);
    }

    @Test
    void returnsPagedMembersWithTotalAndClampedSize() {
        when(memberMapper.selectByGroupIdAndUserId(9L, "u1"))
                .thenReturn(Mono.just(member("u1", 3)));
        when(memberMapper.selectByGroupIdPage(9L, 100, 100L))
                .thenReturn(Flux.just(member("u2", 1), member("u3", 2)));
        when(memberMapper.countByGroupId(9L)).thenReturn(Mono.just(42L));
        when(userMapper.selectByUserIds(anyList()))
                .thenReturn(Flux.just(user("u2", "Bob"), user("u3", "Cara")));

        StepVerifier.create(service.getGroupMembers(request(2, 500), "u1"))
                .assertNext(result -> {
                    assertEquals(200, result.getCode());
                    GroupMembersRes data = result.getData();
                    assertEquals(42L, data.getTotal());
                    assertEquals(2, data.getGroupMembersCount());
                    assertEquals("Bob", data.getGroupMembers(0).getUsername());
                    assertEquals(2, data.getGroupMembers(1).getRole());
                })
                .verifyComplete();
    }

    @Test
    void emptyPageStillReturnsTotal() {
        when(memberMapper.selectByGroupIdAndUserId(9L, "u1"))
                .thenReturn(Mono.just(member("u1", 3)));
        when(memberMapper.selectByGroupIdPage(9L, 20, 0L)).thenReturn(Flux.empty());
        when(memberMapper.countByGroupId(9L)).thenReturn(Mono.just(7L));

        StepVerifier.create(service.getGroupMembers(request(1, 0), "u1"))
                .assertNext(result -> {
                    assertEquals(200, result.getCode());
                    assertEquals(7L, result.getData().getTotal());
                    assertEquals(0, result.getData().getGroupMembersCount());
                })
                .verifyComplete();
    }

    @Test
    void nonMemberIsRejected() {
        when(memberMapper.selectByGroupIdAndUserId(9L, "stranger")).thenReturn(Mono.empty());

        StepVerifier.create(service.getGroupMembers(request(1, 20), "stranger"))
                .assertNext(result -> {
                    assertNotEquals(200, result.getCode());
                    assertEquals("无权查看该群成员", result.getMessage());
                })
                .verifyComplete();
    }

    @Test
    void blankRequesterIsRejected() {
        StepVerifier.create(service.getGroupMembers(request(1, 20), " "))
                .assertNext(result -> assertNotEquals(200, result.getCode()))
                .verifyComplete();
        verify(memberMapper, org.mockito.Mockito.never())
                .selectByGroupIdAndUserId(org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.anyString());
    }

    private static GroupMembersReq request(int page, int size) {
        return GroupMembersReq.newBuilder()
                .setGroupId(9L)
                .setCurrentPage(page)
                .setPageSize(size)
                .build();
    }

    private static TimerGroupMember member(String userId, int role) {
        TimerGroupMember member = new TimerGroupMember();
        member.setGroupId(9L);
        member.setUserId(userId);
        member.setRole(role);
        member.setJoinedAt(LocalDateTime.now());
        return member;
    }

    private static TimerUser user(String userId, String username) {
        TimerUser user = new TimerUser();
        user.setUserId(userId);
        user.setUsername(username);
        user.setAvatar("");
        return user;
    }
}