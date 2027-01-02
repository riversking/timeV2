package com.rivers.approval.provider.impl;

import com.rivers.approval.client.UserServiceClient;
import com.rivers.core.vo.ResultVO;
import com.rivers.proto.RoleUserPageRes;
import com.rivers.proto.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HttpRoleUserProviderTest {

    private UserServiceClient client;

    private HttpRoleUserProvider provider;

    @BeforeEach
    void setUp() {
        client = mock(UserServiceClient.class);
        provider = new HttpRoleUserProvider(client, 3000);
    }

    @Test
    void fetchesAllPagesAndDeduplicates() {
        when(client.getRoleUserPage(any())).thenAnswer(invocation -> {
            int page = invocation.<com.rivers.proto.RoleUserPageReq>getArgument(0).getCurrentPage();
            return Mono.just(ResultVO.ok(page == 1
                    ? page(101, "u1", "u100")
                    : page(101, "u100", "u101")));
        });

        StepVerifier.create(provider.usersOfRole("ROLE_A"))
                .expectNextMatches(users -> users.size() == 101
                        && users.get(0).equals("u1")
                        && users.get(100).equals("u101"))
                .verifyComplete();
    }

    @Test
    void rejectsMemberCountAboveCap() {
        when(client.getRoleUserPage(any()))
                .thenReturn(Mono.just(ResultVO.ok(page(2001, "u1", "u100"))));

        StepVerifier.create(provider.usersOfRole("ROLE_BIG"))
                .expectErrorMatches(e -> e instanceof IllegalStateException
                        && e.getMessage().contains("超过上限"))
                .verify();
    }

    @Test
    void rejectsEmptyRole() {
        when(client.getRoleUserPage(any()))
                .thenReturn(Mono.just(ResultVO.ok(RoleUserPageRes.newBuilder().setTotal(0).build())));

        StepVerifier.create(provider.usersOfRole("ROLE_EMPTY"))
                .expectErrorMatches(e -> e instanceof IllegalStateException
                        && e.getMessage().contains("无可用成员"))
                .verify();
    }

    @Test
    void propagatesPageFailure() {
        when(client.getRoleUserPage(any())).thenAnswer(invocation -> {
            int page = invocation.<com.rivers.proto.RoleUserPageReq>getArgument(0).getCurrentPage();
            return page == 1
                    ? Mono.just(ResultVO.ok(page(101, "u1", "u100", "u100")))
                    : Mono.just(ResultVO.<RoleUserPageRes>fail("boom"));
        });

        StepVerifier.create(provider.usersOfRole("ROLE_FAIL"))
                .expectError(IllegalStateException.class)
                .verify();
    }

    @Test
    void blankRoleReturnsEmptyWithoutRemoteCall() {
        AtomicInteger calls = new AtomicInteger();
        when(client.getRoleUserPage(any())).thenAnswer(invocation -> {
            calls.incrementAndGet();
            return Mono.just(ResultVO.ok(RoleUserPageRes.newBuilder().build()));
        });

        StepVerifier.create(provider.usersOfRole(" "))
                .expectNext(List.of())
                .verifyComplete();
        org.junit.jupiter.api.Assertions.assertEquals(0, calls.get());
    }

    /** 构造分页结果：第一页 100 个 id、第二页剩余 */
    private static RoleUserPageRes page(long total, String firstId, String lastId, String... extra) {
        int from = Integer.parseInt(firstId.substring(1));
        int to = Integer.parseInt(lastId.substring(1));
        RoleUserPageRes.Builder builder = RoleUserPageRes.newBuilder().setTotal(total);
        IntStream.rangeClosed(from, to).forEach(i ->
                builder.addUsers(User.newBuilder().setUserId("u" + i).setUsername("n" + i).build()));
        for (String id : extra) {
            builder.addUsers(User.newBuilder().setUserId(id).setUsername("n" + id).build());
        }
        return builder.build();
    }
}