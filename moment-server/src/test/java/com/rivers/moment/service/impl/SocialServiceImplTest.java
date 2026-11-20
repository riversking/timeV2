package com.rivers.moment.service.impl;

import com.rivers.moment.GetMySocialReq;
import com.rivers.moment.GetMySocialRes;
import com.rivers.moment.LoginUser;
import com.rivers.moment.entity.UserFollow;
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
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SocialServiceImplTest {

    private CommunityMemberRepository communityMemberRepository;

    private UserFollowRepository userFollowRepository;

    private SocialServiceImpl service;

    @BeforeEach
    void setUp() {
        communityMemberRepository = mock(CommunityMemberRepository.class);
        userFollowRepository = mock(UserFollowRepository.class);
        service = new SocialServiceImpl(communityMemberRepository, userFollowRepository);
    }

    @Test
    void returnsPagedListsWithTotalsAndFollowedFlags() {
        when(communityMemberRepository.findTeamIdsByUserId("me")).thenReturn(Flux.just(1, 2));
        when(userFollowRepository.pageFollowing("me", 2, 0L))
                .thenReturn(Flux.just(follow("me", "a"), follow("me", "b")));
        when(userFollowRepository.pageFollowers("me", 2, 0L))
                .thenReturn(Flux.just(follow("a", "me"), follow("b", "me")));
        when(userFollowRepository.countFollowing("me")).thenReturn(Mono.just(5L));
        when(userFollowRepository.countFollowers("me")).thenReturn(Mono.just(4L));
        when(userFollowRepository.findFollowingIdsAmong(eq("me"), anyCollection()))
                .thenReturn(Flux.just("a"));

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
        when(communityMemberRepository.findTeamIdsByUserId("me")).thenReturn(Flux.empty());
        when(userFollowRepository.pageFollowing("me", 20, 0L)).thenReturn(Flux.empty());
        when(userFollowRepository.pageFollowers("me", 20, 0L)).thenReturn(Flux.empty());
        when(userFollowRepository.countFollowing("me")).thenReturn(Mono.just(0L));
        when(userFollowRepository.countFollowers("me")).thenReturn(Mono.just(0L));

        StepVerifier.create(service.getMySocial(request(1, 0)))
                .assertNext(result -> {
                    assertEquals(200, result.getCode());
                    assertEquals(0L, result.getData().getFollowersTotal());
                })
                .verifyComplete();
        verify(userFollowRepository, never()).findFollowingIdsAmong(eq("me"), anyCollection());
    }

    @Test
    void repositoryFailureReturnsBusinessFailure() {
        when(communityMemberRepository.findTeamIdsByUserId("me")).thenReturn(Flux.empty());
        when(userFollowRepository.pageFollowing("me", 20, 0L)).thenReturn(Flux.empty());
        when(userFollowRepository.pageFollowers("me", 20, 0L)).thenReturn(Flux.empty());
        when(userFollowRepository.countFollowing("me"))
                .thenReturn(Mono.error(new IllegalStateException("db down")));
        when(userFollowRepository.countFollowers("me")).thenReturn(Mono.just(0L));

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

    private static UserFollow follow(String followerId, String followeeId) {
        UserFollow follow = new UserFollow();
        follow.setFollowerId(followerId);
        follow.setFollowerName(followerId.toUpperCase());
        follow.setFolloweeId(followeeId);
        follow.setFolloweeName(followeeId.toUpperCase());
        return follow;
    }
}