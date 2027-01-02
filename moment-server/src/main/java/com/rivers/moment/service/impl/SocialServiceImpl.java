package com.rivers.moment.service.impl;

import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.moment.FollowUserReq;
import com.rivers.moment.GetMySocialReq;
import com.rivers.moment.GetMySocialRes;
import com.rivers.moment.JoinCommunityReq;
import com.rivers.moment.LeaveCommunityReq;
import com.rivers.moment.SocialUser;
import com.rivers.moment.UnfollowUserReq;
import com.rivers.moment.entity.UserFollow;
import com.rivers.moment.repository.CommunityMemberRepository;
import com.rivers.moment.repository.UserFollowRepository;
import com.rivers.moment.entity.CommunityMember;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.moment.service.ISocialService;
import com.rivers.moment.service.impl.SocialSseService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.stream.Collectors;

import static com.rivers.core.util.ValueUtils.defaultString;

/**
 * <p>
 * 球队社区与用户关注 服务实现类
 * </p>
 *
 * @author rivers
 * @since 2026-10-18
 */
@Slf4j
@Service
public class SocialServiceImpl implements ISocialService {

    private final CommunityMemberRepository communityMemberRepository;
    private final UserFollowRepository userFollowRepository;
    private final SocialSseService socialSseService;

    public SocialServiceImpl(CommunityMemberRepository communityMemberRepository,
                             UserFollowRepository userFollowRepository,
                             SocialSseService socialSseService) {
        this.communityMemberRepository = communityMemberRepository;
        this.userFollowRepository = userFollowRepository;
        this.socialSseService = socialSseService;
    }

    @Override
    public Mono<ResultVO<Void>> joinCommunity(JoinCommunityReq req) {
        int teamId = req.getTeamId();
        if (teamId <= 0) {
            return Mono.just(ResultVO.fail("球队ID不能为空"));
        }
        String userId = req.getLoginUser().getUserId();
        String userName = defaultString(req.getLoginUser().getUsername());
        return complete(communityMemberRepository.upsert(teamId, userId, userName), "加入社区失败");
    }

    @Override
    public Mono<ResultVO<Void>> leaveCommunity(LeaveCommunityReq req) {
        int teamId = req.getTeamId();
        if (teamId <= 0) {
            return Mono.just(ResultVO.fail("球队ID不能为空"));
        }
        String userId = req.getLoginUser().getUserId();
        return complete(communityMemberRepository.leave(teamId, userId), "退出社区失败");
    }

    @Override
    public Mono<ResultVO<GetMySocialRes>> getMySocial(GetMySocialReq req) {
        String userId = req.getLoginUser().getUserId();
        int followingPage = PageUtils.page(req.getFollowingPage());
        int followerPage = PageUtils.page(req.getFollowerPage());
        int followingSize = PageUtils.size(req.getFollowingPageSize());
        int followerSize = PageUtils.size(req.getFollowerPageSize());

        Mono<List<Integer>> teamIds = communityMemberRepository
                .selectList(LambdaQuery.of(CommunityMember.class)
                        .eq(CommunityMember::getUserId, userId)
                        .orderByDesc(CommunityMember::getId))
                .map(CommunityMember::getTeamId)
                .collectList();
        Mono<List<UserFollow>> following = userFollowRepository
                .selectPage(LambdaQuery.of(UserFollow.class)
                        .eq(UserFollow::getFollowerId, userId)
                        .orderByDesc(UserFollow::getId), followingPage, followingSize)
                .flatMap(result -> Mono.just(result.records()));
        Mono<List<UserFollow>> followers = userFollowRepository
                .selectPage(LambdaQuery.of(UserFollow.class)
                        .eq(UserFollow::getFolloweeId, userId)
                        .orderByDesc(UserFollow::getId), followerPage, followerSize)
                .flatMap(result -> Mono.just(result.records()));
        Mono<Long> followingTotal = userFollowRepository
                .selectCount(LambdaQuery.of(UserFollow.class).eq(UserFollow::getFollowerId, userId));
        Mono<Long> followersTotal = userFollowRepository
                .selectCount(LambdaQuery.of(UserFollow.class).eq(UserFollow::getFolloweeId, userId));

        return Mono.zip(teamIds, following, followers, followingTotal, followersTotal)
                .flatMap(tuple -> markFollowed(userId, tuple.getT3())
                        .map(followerUsers -> ResultVO.ok(GetMySocialRes.newBuilder()
                                .addAllCommunityTeamIds(tuple.getT1())
                                .addAllFollowing(tuple.getT2().stream()
                                        .map(item -> socialUser(item.getFolloweeId(),
                                                item.getFolloweeName(), false))
                                        .toList())
                                .addAllFollowers(followerUsers)
                                .setFollowingTotal(tuple.getT4())
                                .setFollowersTotal(tuple.getT5())
                                .build())))
                .onErrorResume(e -> {
                    log.error("获取社交数据失败: userId={}, {}", userId, e.getMessage());
                    return Mono.just(ResultVO.fail("获取社交数据失败"));
                });
    }

    /**
     * 粉丝页逐条标注“我是否已回关”（只查当前页 id，避免加载全量关注集合）
     */
    private Mono<List<SocialUser>> markFollowed(String me, List<UserFollow> followers) {
        List<String> ids = followers.stream()
                .map(UserFollow::getFollowerId)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Mono.just(List.of());
        }
        return userFollowRepository.selectList(LambdaQuery.of(UserFollow.class)
                        .eq(UserFollow::getFollowerId, me)
                        .in(UserFollow::getFolloweeId, ids))
                .map(UserFollow::getFolloweeId)
                .collect(Collectors.toSet())
                .map(followedIds -> followers.stream()
                        .map(item -> socialUser(item.getFollowerId(), item.getFollowerName(),
                                followedIds.contains(item.getFollowerId())))
                        .toList());
    }

    @Override
    public Mono<ResultVO<Void>> followUser(FollowUserReq req) {
        String followerId = req.getLoginUser().getUserId();
        String targetUserId = StringUtils.trimToEmpty(req.getTargetUserId());
        if (targetUserId.isEmpty()) {
            return Mono.just(ResultVO.fail("被关注用户不能为空"));
        }
        if (targetUserId.equals(followerId)) {
            return Mono.just(ResultVO.fail("不能关注自己"));
        }
        String followerName = defaultString(req.getLoginUser().getUsername());
        String targetUserName = StringUtils.defaultIfBlank(
                StringUtils.trimToEmpty(req.getTargetUserName()), targetUserId);
        return complete(userFollowRepository.upsert(
                followerId, followerName, targetUserId, targetUserName), "关注失败")
                .flatMap(result -> Integer.valueOf(200).equals(result.getCode())
                        ? notifySocialChanged(followerId, targetUserId).thenReturn(result)
                        : Mono.just(result));
    }

    @Override
    public Mono<ResultVO<Void>> unfollowUser(UnfollowUserReq req) {
        String followerId = req.getLoginUser().getUserId();
        String targetUserId = StringUtils.trimToEmpty(req.getTargetUserId());
        if (targetUserId.isEmpty()) {
            return Mono.just(ResultVO.fail("被关注用户不能为空"));
        }
        return complete(userFollowRepository.unfollow(followerId, targetUserId), "取消关注失败")
                .flatMap(result -> Integer.valueOf(200).equals(result.getCode())
                        ? notifySocialChanged(followerId, targetUserId).thenReturn(result)
                        : Mono.just(result));
    }

    private Mono<Void> notifySocialChanged(String followerId, String targetUserId) {
        socialSseService.notifyUser(followerId);
        socialSseService.notifyUser(targetUserId);
        return Mono.empty();
    }

    private static SocialUser socialUser(String userId, String userName, boolean followed) {
        return SocialUser.newBuilder()
                .setUserId(defaultString(userId))
                .setUserName(defaultString(userName))
                .setFollowed(followed)
                .build();
    }

    private static Mono<ResultVO<Void>> complete(Mono<Long> action, String failMessage) {
        return action.thenReturn(ResultVO.<Void>ok())
                .onErrorResume(e -> {
                    log.error("{}: {}", failMessage, e.getMessage());
                    return Mono.just(ResultVO.fail(failMessage));
                });
    }
}
