package com.rivers.user.repository;

import com.rivers.user.entity.TimerRole;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 角色表 Repository（R2DBC）
 */
public interface TimerRoleRepository extends R2dbcPlusRepository<TimerRole> {

    default Mono<TimerRole> findByRoleCode(String roleCode) {
        return selectFirst(LambdaQuery.of(TimerRole.class).eq(TimerRole::getRoleCode, roleCode));
    }

    default Mono<Boolean> existsByRoleCode(String roleCode) {
        return selectCount(LambdaQuery.of(TimerRole.class).eq(TimerRole::getRoleCode, roleCode))
                .map(count -> count > 0);
    }

    @Modifying
    @Query("""
            UPDATE timer_role SET role_code = :roleCode, role_name = :roleName,
            update_user = :updateUser, update_time = NOW()
            WHERE id = :id AND is_deleted = 0
            """)
    Mono<Long> updateRole(long id, String roleCode, String roleName, String updateUser);

    @Modifying
    @Query("UPDATE timer_role SET is_deleted = 1, update_time = NOW() WHERE id = :id AND is_deleted = 0")
    Mono<Long> softDeleteById(long id);
}
