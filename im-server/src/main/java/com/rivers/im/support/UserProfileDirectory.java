package com.rivers.im.support;

import com.rivers.im.record.UserProfile;

import com.rivers.im.mapper.PortalUserMapper;
import com.rivers.im.mapper.TimerUserMapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * IM 用户资料目录：同时兼容后台账号（timer_user）与门户账号（portal_user）
 */
@Component
@RequiredArgsConstructor
public class UserProfileDirectory {

    private final TimerUserMapper timerUserMapper;

    private final PortalUserMapper portalUserMapper;

    public Mono<Map<String, UserProfile>> load(List<String> userIds) {
        List<String> distinctIds = userIds.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        if (distinctIds.isEmpty()) {
            return Mono.just(Map.of());
        }
        Flux<UserProfile> timerUsers = timerUserMapper.selectByUserIds(distinctIds)
                .map(user -> new UserProfile(user.getUserId(), user.getUsername(), user.getAvatar()));
        Flux<UserProfile> portalUsers = portalUserMapper.selectByPortalUserIds(distinctIds)
                .map(user -> new UserProfile(user.getPortalUserId(), user.getUsername(), user.getAvatar()));
        return Flux.merge(timerUsers, portalUsers)
                .collectList()
                .map(list -> list.stream().collect(Collectors.toMap(
                        UserProfile::userId, profile -> profile, (first, _) -> first)));
    }
}
