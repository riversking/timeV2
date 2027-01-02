package com.rivers.user.repository;

import com.rivers.user.entity.TimerUserRole;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;

/**
 * 用户-角色关联 Repository（R2DBC）
 */
public interface TimerUserRoleRepository extends R2dbcPlusRepository<TimerUserRole> {

    default Flux<TimerUserRole> findByUserId(String userId) {
        return selectList(LambdaQuery.of(TimerUserRole.class).eq(TimerUserRole::getUserId, userId));
    }

    default Flux<TimerUserRole> findByRoleCodeAndUserIdIn(String roleCode, Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Flux.empty();
        }
        return selectList(LambdaQuery.of(TimerUserRole.class)
                .eq(TimerUserRole::getRoleCode, roleCode)
                .in(TimerUserRole::getUserId, userIds));
    }

    @Modifying
    @Query("""
            UPDATE timer_user_role SET is_deleted = 1, update_time = NOW()
            WHERE role_code = :roleCode AND user_id IN (:userIds) AND is_deleted = 0
            """)
    Mono<Long> softDeleteByRoleCodeAndUserIdIn(String roleCode, Collection<String> userIds);
}
