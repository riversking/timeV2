package com.rivers.approval.provider.impl;

import com.rivers.approval.provider.RoleUserProvider;

import com.rivers.approval.client.UserServiceClient;
import com.rivers.proto.RoleUserPageReq;
import com.rivers.proto.RoleUserPageRes;
import com.rivers.proto.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 角色用户解析：调用 user-server 角色用户分页接口。
 * 角色成员可能超过单页上限，按 total 翻页取全（上限 {@link #MAX_PAGES} 页，超出显式失败）；
 * 查询失败或角色无成员时快速失败（不再退化为字面处理人），由 MQ 重试/DLQ 承接。
 *
 * @author rivers
 * @since 2026-11-17
 */
@Component
@Slf4j
public class HttpRoleUserProvider implements RoleUserProvider {

    /** 与 user-server 侧 pageSize 上限保持一致 */
    private static final int PAGE_SIZE = 100;

    /** 翻页上限（最多 2000 名成员），防止异常数据导致无限翻页 */
    private static final int MAX_PAGES = 20;

    private final UserServiceClient userServiceClient;
    private final Duration timeout;

    public HttpRoleUserProvider(UserServiceClient userServiceClient,
                                @Value("${approval.role-lookup.timeout-ms:10000}") long timeoutMs) {
        this.userServiceClient = userServiceClient;
        this.timeout = Duration.ofMillis(timeoutMs);
    }

    @Override
    public Mono<List<String>> usersOfRole(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return Mono.just(List.of());
        }
        return fetchPage(roleCode, 1)
                .flatMap(firstPage -> collectAllPages(roleCode, firstPage))
                .flatMap(users -> users.isEmpty()
                        ? Mono.error(new IllegalStateException("角色无可用成员: " + roleCode))
                        : Mono.just(users))
                .onErrorMap(e -> {
                    log.error("[RoleUserProvider] 角色用户查询失败 role={}, cause={}",
                            roleCode, e.toString());
                    return e instanceof IllegalStateException
                            ? e : new IllegalStateException("角色用户查询失败: " + roleCode, e);
                });
    }

    private Mono<RoleUserPageRes> fetchPage(String roleCode, int currentPage) {
        return userServiceClient.getRoleUserPage(RoleUserPageReq.newBuilder()
                        .setRoleCode(roleCode)
                        .setCurrentPage(currentPage)
                        .setPageSize(PAGE_SIZE)
                        .build())
                .timeout(timeout)
                .retryWhen(reactor.util.retry.Retry.fixedDelay(1, Duration.ofMillis(500)))
                .map(result -> {
                    if (result == null || !Integer.valueOf(200).equals(result.getCode())
                            || result.getData() == null) {
                        throw new IllegalStateException("角色用户查询失败: " + roleCode);
                    }
                    return result.getData();
                });
    }

    private Mono<List<String>> collectAllPages(String roleCode, RoleUserPageRes firstPage) {
        long total = Math.max(firstPage.getTotal(), firstPage.getUsersList().size());
        long maxMembers = (long) PAGE_SIZE * MAX_PAGES;
        if (total > maxMembers) {
            return Mono.error(new IllegalStateException(
                    "角色成员数超过上限 " + maxMembers + ": " + roleCode + "（" + total + "）"));
        }
        int totalPages = (int) Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        if (totalPages > 1) {
            log.info("[RoleUserProvider] 角色成员跨页 role={}, total={}, pages={}",
                    roleCode, total, totalPages);
        }
        return Flux.range(2, Math.max(0, totalPages - 1))
                .concatMap(page -> fetchPage(roleCode, page).map(RoleUserPageRes::getUsersList))
                .collectList()
                .map(rest -> {
                    List<User> all = new ArrayList<>(firstPage.getUsersList());
                    rest.forEach(all::addAll);
                    return all.stream()
                            .map(User::getUserId)
                            .filter(userId -> userId != null && !userId.isBlank())
                            .distinct()
                            .toList();
                });
    }
}