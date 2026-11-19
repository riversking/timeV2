package com.rivers.user.service.impl;

import com.rivers.core.vo.ResultVO;
import com.rivers.proto.DiscoverPortalUser;
import com.rivers.proto.DiscoverPortalUserReq;
import com.rivers.proto.DiscoverPortalUserRes;
import com.rivers.proto.PortalProfileRes;
import com.rivers.proto.PortalUser;
import com.rivers.proto.PortalUserPageReq;
import com.rivers.proto.PortalUserPageRes;
import com.rivers.proto.SavePortalUserReq;
import com.rivers.proto.UpdatePortalUserStatusReq;
import com.rivers.user.entity.PortalUserEntity;
import com.rivers.user.repository.PortalUserRepository;
import com.rivers.user.service.IPortalUserService;
import com.rivers.user.util.PasswordHasher;
import com.rivers.user.util.PortalAccountValidator;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 门户用户管理（后台创建 / 分页 / 启停）
 *
 * @author xx
 * @since 2026-11-06
 */
@Service
@Slf4j
public class PortalUserServiceImpl implements IPortalUserService {

    private static final Integer NOT_DELETED = 0;
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String PORTAL_DISABLED_PREFIX = "portal:user:disabled:";
    private static final Duration PORTAL_DISABLED_TTL = Duration.ofDays(30);

    private final PortalUserRepository portalUserRepository;

    private final ReactiveStringRedisTemplate redisTemplate;

    public PortalUserServiceImpl(PortalUserRepository portalUserRepository,
                                 ReactiveStringRedisTemplate redisTemplate) {
        this.portalUserRepository = portalUserRepository;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Mono<ResultVO<PortalUserPageRes>> getPortalUserPage(PortalUserPageReq req) {
        int currentPage = Math.max(1, req.getCurrentPage());
        int pageSize = Math.clamp(req.getPageSize(), 1, 100);
        long offset = (long) (currentPage - 1) * pageSize;
        String username = StringUtils.defaultString(req.getUsername());
        String nickname = StringUtils.defaultString(req.getNickname());
        return portalUserRepository.countByFilter(username, nickname)
                .flatMap(total -> {
                    if (total == 0) {
                        return Mono.just(ResultVO.ok(PortalUserPageRes.newBuilder().build()));
                    }
                    return portalUserRepository.pageByFilter(username, nickname, pageSize, offset)
                            .map(this::toProto)
                            .collectList()
                            .map(users -> ResultVO.ok(PortalUserPageRes.newBuilder()
                                    .setTotal(total)
                                    .addAllUsers(users)
                                    .build()));
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("查询门户用户分页失败", e);
                    return Mono.just(ResultVO.fail("加载门户用户失败"));
                });
    }

    @Override
    public Mono<ResultVO<PortalProfileRes>> getPortalProfile(String portalUserId) {
        if (StringUtils.isBlank(portalUserId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        return portalUserRepository.findByPortalUserIdAndIsDeleted(portalUserId, NOT_DELETED)
                .map(user -> ResultVO.ok(PortalProfileRes.newBuilder()
                        .setPortalUserId(StringUtils.defaultString(user.getPortalUserId()))
                        .setUsername(StringUtils.defaultString(user.getUsername()))
                        .setNickname(StringUtils.defaultString(user.getNickname()))
                        .setAvatar(StringUtils.defaultString(user.getAvatar()))
                        .setCreateTime(user.getCreateTime() == null
                                ? "" : DATE_TIME_FORMATTER.format(user.getCreateTime()))
                        .setJerseyNumber(user.getJerseyNumber() == null ? 0 : user.getJerseyNumber())
                        .setJerseyCustomized(user.getJerseyNumber() != null)
                        .build()))
                .switchIfEmpty(Mono.just(ResultVO.<PortalProfileRes>fail("用户不存在")))
                .onErrorResume(Exception.class, e -> {
                    log.error("查询门户用户资料失败", e);
                    return Mono.just(ResultVO.fail("查询失败"));
                });
    }

    @Override
    public Mono<ResultVO<DiscoverPortalUserRes>> discoverPortalUsers(DiscoverPortalUserReq req,
                                                                    String currentUserId) {
        if (StringUtils.isBlank(currentUserId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        int currentPage = Math.max(1, req.getCurrentPage());
        int pageSize = Math.clamp(req.getPageSize(), 1, 50);
        long offset = (long) (currentPage - 1) * pageSize;
        String keyword = StringUtils.trimToEmpty(req.getKeyword());
        return portalUserRepository.countDiscover(currentUserId, keyword)
                .flatMap(total -> {
                    if (total == 0) {
                        return Mono.just(ResultVO.ok(DiscoverPortalUserRes.newBuilder().build()));
                    }
                    return portalUserRepository.pageDiscover(currentUserId, keyword, pageSize, offset)
                            .map(user -> DiscoverPortalUser.newBuilder()
                                    .setPortalUserId(StringUtils.defaultString(user.getPortalUserId()))
                                    .setUsername(StringUtils.defaultString(user.getUsername()))
                                    .setNickname(StringUtils.defaultString(user.getNickname()))
                                    .build())
                            .collectList()
                            .map(users -> ResultVO.ok(DiscoverPortalUserRes.newBuilder()
                                    .setTotal(total)
                                    .addAllUsers(users)
                                    .build()));
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("发现用户查询失败", e);
                    return Mono.just(ResultVO.fail("加载用户失败"));
                });
    }

    @Override
    public Mono<ResultVO<Void>> updatePortalJersey(int jerseyNumber, String portalUserId) {
        if (StringUtils.isBlank(portalUserId)) {
            return Mono.just(ResultVO.fail("未登录"));
        }
        if (jerseyNumber < 0 || jerseyNumber > 99) {
            return Mono.just(ResultVO.fail("球衣号码需为 0-99"));
        }
        return portalUserRepository.updateJerseyNumber(portalUserId, jerseyNumber)
                .flatMap(rows -> rows == 0
                        ? Mono.just(ResultVO.<Void>fail("用户不存在"))
                        : Mono.just(ResultVO.<Void>ok()))
                .onErrorResume(Exception.class, e -> {
                    log.error("更新球衣号码失败", e);
                    return Mono.just(ResultVO.fail("操作失败"));
                });
    }

    @Override
    public Mono<ResultVO<Void>> savePortalUser(SavePortalUserReq req) {
        String username = StringUtils.trimToEmpty(req.getUsername());
        String password = req.getPassword();
        String invalid = PortalAccountValidator.validate(username, password);
        if (invalid != null) {
            return Mono.just(ResultVO.fail(invalid));
        }
        return portalUserRepository.existsByUsernameAndIsDeleted(username, NOT_DELETED)
                .flatMap(exists -> {
                    if (Boolean.TRUE.equals(exists)) {
                        return Mono.just(ResultVO.<Void>fail("用户名已存在"));
                    }
                    return Mono.fromCallable(() -> {
                        PortalUserEntity user = new PortalUserEntity();
                        user.setPortalUserId("P" + UUID.randomUUID().toString().replace("-", "")
                                .substring(0, 16).toUpperCase());
                        user.setUsername(username);
                        user.setSalt(PasswordHasher.generateSalt());
                        user.setPassword(PasswordHasher.hash(password, user.getSalt()));
                        user.setNickname(StringUtils.defaultIfBlank(req.getNickname(), username));
                        user.setPhone(StringUtils.defaultString(req.getPhone()));
                        user.setCreateTime(LocalDateTime.now());
                        user.setUpdateTime(LocalDateTime.now());
                        return user;
                    })
                    .subscribeOn(Schedulers.boundedElastic())
                    .flatMap(portalUserRepository::save)
                    .doOnNext(saved -> log.info("后台创建门户用户: username={}, portalUserId={}",
                            username, saved.getPortalUserId()))
                    .thenReturn(ResultVO.<Void>ok());
                })
                .onErrorResume(DuplicateKeyException.class,
                        e -> Mono.just(ResultVO.<Void>fail("用户名已存在")))
                .onErrorResume(Exception.class, e -> {
                    log.error("创建门户用户失败", e);
                    return Mono.just(ResultVO.fail("创建失败"));
                });
    }

    @Override
    public Mono<ResultVO<Void>> updatePortalUserStatus(UpdatePortalUserStatusReq req) {
        String isDisable = req.getIsDisable();
        if (!"0".equals(isDisable) && !"1".equals(isDisable)) {
            return Mono.just(ResultVO.fail("状态值非法"));
        }
        return portalUserRepository.updateDisable(req.getId(), isDisable)
                .flatMap(rows -> {
                    if (rows == 0) {
                        return Mono.just(ResultVO.<Void>fail("用户不存在"));
                    }
                    return portalUserRepository.findById(req.getId())
                            .flatMap(user -> syncDisabledMark(user.getPortalUserId(), isDisable))
                            .thenReturn(ResultVO.<Void>ok());
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("更新门户用户状态失败", e);
                    return Mono.just(ResultVO.fail("操作失败"));
                });
    }

    /**
     * 禁用标记供网关拒绝已签发会话；启用时删除。标记 TTL 与会话绝对期限一致。
     */
    private Mono<Void> syncDisabledMark(String portalUserId, String isDisable) {
        if (StringUtils.isBlank(portalUserId)) {
            return Mono.empty();
        }
        String key = PORTAL_DISABLED_PREFIX + portalUserId;
        Mono<Void> action = "1".equals(isDisable)
                ? redisTemplate.opsForValue().set(key, "1", PORTAL_DISABLED_TTL).then()
                : redisTemplate.delete(key).then();
        return action.onErrorResume(e -> {
            log.error("同步门户用户禁用标记失败: portalUserId={}, disable={}", portalUserId, isDisable, e);
            return Mono.empty();
        });
    }

    private PortalUser toProto(PortalUserEntity user) {
        return PortalUser.newBuilder()
                .setId(user.getId())
                .setPortalUserId(StringUtils.defaultString(user.getPortalUserId()))
                .setUsername(StringUtils.defaultString(user.getUsername()))
                .setNickname(StringUtils.defaultString(user.getNickname()))
                .setPhone(StringUtils.defaultString(user.getPhone()))
                .setIsDisable(StringUtils.defaultString(user.getIsDisable()))
                .setCreateTime(user.getCreateTime() == null
                        ? "" : DATE_TIME_FORMATTER.format(user.getCreateTime()))
                .build();
    }
}
