package com.rivers.im.service.impl;

import com.rivers.core.proto.ProtoBeanMapper;
import com.rivers.core.proto.ProtoCopyOptions;
import com.rivers.core.util.PageUtils;
import com.rivers.core.vo.ResultVO;
import com.rivers.im.entity.TimerFriend;
import com.rivers.im.entity.TimerFriendRequest;
import com.rivers.im.mapper.TimerFriendMapper;
import com.rivers.im.mapper.TimerFriendRequestMapper;
import com.rivers.im.service.IFriendService;
import com.rivers.im.support.UserProfile;
import com.rivers.im.support.UserProfileDirectory;
import com.rivers.proto.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import static com.rivers.core.util.ValueUtils.defaultLong;
import static com.rivers.core.util.ValueUtils.defaultString;

@Service
@Slf4j
public class FriendServiceImpl implements IFriendService {

    private final TimerFriendRequestMapper friendRequestMapper;
    private final TimerFriendMapper friendMapper;
    private final UserProfileDirectory userProfileDirectory;

    public FriendServiceImpl(TimerFriendRequestMapper friendRequestMapper, TimerFriendMapper friendMapper,
                             UserProfileDirectory userProfileDirectory) {
        this.friendRequestMapper = friendRequestMapper;
        this.friendMapper = friendMapper;
        this.userProfileDirectory = userProfileDirectory;
    }

    @Override
    public Mono<ResultVO<FriendRequestPageRes>> getFriendRequestPage(FriendRequestPageReq friendRequestPageReq) {
        int pageSize = PageUtils.size(friendRequestPageReq.getPageSize());
        String lastCreateTime = friendRequestPageReq.getLastCreateTime();
        long lastId = friendRequestPageReq.getLastId();
        LoginUser loginUser = friendRequestPageReq.getLoginUser();
        if (loginUser == null || loginUser.getUserId().isBlank()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        String userId = loginUser.getUserId();
        Flux<TimerFriendRequest> dataFlux = friendRequestMapper.selectFriendRequestByPage(
                userId,
                StringUtils.isNotBlank(lastCreateTime) ?
                        LocalDateTime.parse(lastCreateTime, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        : LocalDateTime.of(9999, 12, 31, 23, 59, 59),
                lastId == 0 ? Long.MAX_VALUE : lastId,
                pageSize);
        return dataFlux.collectList()
                .flatMap(i -> {
                    if (CollectionUtils.isEmpty(i)) {
                        return Mono.just(ResultVO.ok(FriendRequestPageRes.newBuilder()
                                .setHasMore("0")
                                .build()));
                    }
                    boolean hasMore = i.size() == pageSize;
                    List<String> opponentIds = i.stream()
                            .map(TimerFriendRequest::getOpponentId)
                            .distinct()
                            .toList();
                    return userProfileDirectory.load(opponentIds)
                            .map(userMap -> {
                                List<FriendRequestRes> list = i.stream()
                                        .map(f -> {
                                            UserProfile user = userMap.get(f.getOpponentId());
                                            if (user == null) {
                                                return FriendRequestRes.newBuilder()
                                                        .setFriendId(defaultString(f.getOpponentId()))
                                                        .setFriendName("用户已注销")
                                                        .build();
                                            }
                                            return toFriendRequestRes(f, user);
                                        })
                                        .toList();
                                FriendRequestPageRes friendRequestPageRes = FriendRequestPageRes.newBuilder()
                                        .setHasMore(hasMore ? "1" : "0")
                                        .addAllFriendRequests(list)
                                        .build();
                                return ResultVO.ok(friendRequestPageRes);
                            });
                })
                .onErrorResume(e -> {
                    log.error("❌ [Friend] 获取好友请求分页失败: userId={}", userId, e);
                    return Mono.just(ResultVO.fail("获取好友请求失败"));
                });
    }

    @Override
    public Mono<ResultVO<FriendListRes>> getFriendList(FriendListReq friendListReq) {
        LoginUser loginUser = friendListReq.getLoginUser();
        if (loginUser == null || loginUser.getUserId().isBlank()) {
            return Mono.just(ResultVO.fail(401, "缺少登录身份"));
        }
        String userId = loginUser.getUserId();
        Flux<TimerFriend> timerFriendFlux = friendMapper.selectAllFriendsByUserId(userId);
        return timerFriendFlux.collectList()
                .flatMap(i -> {
                    if (CollectionUtils.isEmpty(i)) {
                        return Mono.just(ResultVO.ok(FriendListRes.newBuilder().build()));
                    }
                    List<String> friendIds = i.stream()
                            .map(TimerFriend::getFriendId)
                            .distinct()
                            .toList();
                    return userProfileDirectory.load(friendIds)
                            .map(userMap -> {
                                List<FriendDetailRes> list = i.stream()
                                        .map(f -> {
                                            UserProfile user = userMap.get(f.getFriendId());
                                            if (user == null) {
                                                return FriendDetailRes.newBuilder()
                                                        .setFriendId(defaultString(f.getFriendId()))
                                                        .setFriendName("未知用户")
                                                        .build();
                                            }
                                            return toFriendDetailRes(f, user);
                                        })
                                        .toList();
                                FriendListRes friendListRes = FriendListRes.newBuilder()
                                        .addAllFriendList(list)
                                        .build();
                                return ResultVO.ok(friendListRes);
                            });
                })
                .onErrorResume(e -> {
                    log.error("❌ [Friend] 获取好友列表失败: userId={}", userId, e);
                    return Mono.just(ResultVO.fail("获取好友列表失败"));
                });
    }
    private static FriendRequestRes toFriendRequestRes(TimerFriendRequest request, UserProfile user) {
        return ProtoBeanMapper.copy(request, FriendRequestRes.newBuilder(), ProtoCopyOptions.DATE_TIME)
                .setRequestId(defaultLong(request.getId()))
                .setFriendId(defaultString(user.userId()))
                .setFriendName(defaultString(user.username()))
                .setFriendAvatar(defaultString(user.avatar()))
                .setRemark(defaultString(request.getMessage()))
                .setStatus(Optional.ofNullable(TimerFriendRequest.Status.of(request.getStatus()))
                        .map(TimerFriendRequest.Status::getDesc).orElse(""))
                .setDirection(Optional.ofNullable(TimerFriendRequest.Direction.of(request.getDirection()))
                        .map(TimerFriendRequest.Direction::getDesc).orElse(""))
                .build();
    }

    private static FriendDetailRes toFriendDetailRes(TimerFriend friend, UserProfile user) {
        return ProtoBeanMapper.copy(friend, FriendDetailRes.newBuilder())
                .setFriendId(defaultString(user.userId()))
                .setFriendName(defaultString(user.username()))
                .setFriendAvatar(defaultString(user.avatar()))
                .build();
    }
}
