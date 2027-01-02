package com.rivers.moment.service.impl;

import com.rivers.moment.GetMySocialReq;
import com.rivers.moment.GetMySocialRes;
import com.rivers.moment.LoginUser;
import com.rivers.moment.entity.CommunityMember;
import com.rivers.moment.entity.UserFollow;
import com.rivers.r2dbc.plus.support.PageResult;
import com.rivers.moment.repository.CommunityMemberRepository;
import com.rivers.moment.repository.UserFollowRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SocialServiceImplTest {

    private CommunityMemberRepository communityMemberRepository;

    private UserFollowRepository userFollowRepository;

    private SocialSseService socialSseService;

    private SocialServiceImpl service;

    @BeforeEach
    void setUp() {
        communityMemberRepository = mock(CommunityMemberRepository.class);
        userFollowRepository = mock(UserFollowRepository.class);
        socialSseService = mock(SocialSseService.class);
        service = new SocialServiceImpl(communityMemberRepository, userFollowRepository, socialSseService);
    }

    @Test
    void returnsPagedListsWithTotalsAndFollowedFlags() {
        when(communityMemberRepository.selectList(any()))
                .thenReturn(Flux.just(communityMember(1), communityMember(2)));
        when(userFollowRepository.selectPage(any(), any(Integer.class), any(Integer.class)))
                .thenReturn(
                        Mono.just(new PageResult<>(
                                java.util.List.of(follow("me", "a"), follow("me", "b")), 5L, 1, 2)),
                        Mono.just(new PageResult<>(
                                java.util.List.of(follow("a", "me"), follow("b", "me")), 4L, 1, 2)));
        when(userFollowRepository.selectCount(any()))
                .thenReturn(Mono.just(5L), Mono.just(4L));
        when(userFollowRepository.selectList(any()))
                .thenReturn(Flux.just(follow("me", "a")));

        StepVerifier.create(service.getMySocial(request(1, 2)))
                .assertNext(result -> {
                    assertEquals(200, result.getCode());
                    GetMySocialRes data = result.getData();
                    assertEquals(5L, data.getFollowingTotal());
                    assertEquals(4L, data.getFollowersTotal());
                    assertEquals(2, data.getCommunityTeamIdsCount());
                    assertEquals(2, data.getFollowingCount());
                    assertEquals(2, data.getFollowersCount());
                    assertTrue(data.getFollowers(0).getFollowed());
                    assertFalse(data.getFollowers(1).getFollowed());
                    assertEquals("a", data.getFollowing(0).getUserId());
                })
                .verifyComplete();
    }

    @Test
    void emptyFollowerPageSkipsFollowedLookup() {
        when(communityMemberRepository.selectList(any())).thenReturn(Flux.empty());
        when(userFollowRepository.selectPage(any(), any(Integer.class), any(Integer.class)))
                .thenReturn(Mono.just(new PageResult<>(java.util.List.of(), 0L, 1, 20)));
        when(userFollowRepository.selectCount(any()))
                .thenReturn(Mono.just(0L), Mono.just(0L));

        StepVerifier.create(service.getMySocial(request(1, 0)))
                .assertNext(result -> {
                    assertEquals(200, result.getCode());
                    assertEquals(0L, result.getData().getFollowersTotal());
                })
                .verifyComplete();
        verify(userFollowRepository, never()).selectList(any());
    }

    @Test
    void repositoryFailureReturnsBusinessFailure() {
        when(communityMemberRepository.selectList(any())).thenReturn(Flux.empty());
        when(userFollowRepository.selectPage(any(), any(Integer.class), any(Integer.class)))
                .thenReturn(Mono.just(new PageResult<>(java.util.List.of(), 0L, 1, 20)));
        when(userFollowRepository.selectCount(any()))
                .thenReturn(Mono.error(new IllegalStateException("db down")), Mono.just(0L));

        StepVerifier.create(service.getMySocial(request(1, 0)))
                .assertNext(result -> {
                    assertNotEquals(200, result.getCode());
                    assertEquals("获取社交数据失败", result.getMessage());
                })
                .verifyComplete();
    }

    private static GetMySocialReq request(int page, int size) {
        return GetMySocialReq.newBuilder()
                .setLoginUser(LoginUser.newBuilder().setUserId("me").setUsername("me").build())
                .setFollowingPage(page)
                .setFollowingPageSize(size)
                .setFollowerPage(page)
                .setFollowerPageSize(size)
                .build();
    }

    private static CommunityMember communityMember(int teamId) {
        CommunityMember member = new CommunityMember();
        member.setTeamId(teamId);
        member.setUserId("me");
        return member;
    }

    private static UserFollow follow(String followerId, String followeeId) {
        UserFollow follow = new UserFollow();
        follow.setFollowerId(followerId);
        follow.setFollowerName(followerId.toUpperCase());
        follow.setFolloweeId(followeeId);
        follow.setFolloweeName(followeeId.toUpperCase());
        return follow;
    }
}