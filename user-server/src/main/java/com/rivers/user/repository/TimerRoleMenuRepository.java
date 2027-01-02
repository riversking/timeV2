package com.rivers.user.repository;

import com.rivers.user.entity.TimerRoleMenu;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;

/**
 * 角色-菜单关联 Repository（R2DBC）
 */
public interface TimerRoleMenuRepository extends R2dbcPlusRepository<TimerRoleMenu> {

    default Flux<TimerRoleMenu> findByRoleCode(String roleCode) {
        return selectList(LambdaQuery.of(TimerRoleMenu.class)
                .eq(TimerRoleMenu::getRoleCode, roleCode));
    }

    default Flux<TimerRoleMenu> findByRoleCodeIn(Collection<String> roleCodes) {
        if (roleCodes == null || roleCodes.isEmpty()) {
            return Flux.empty();
        }
        return selectList(LambdaQuery.of(TimerRoleMenu.class)
                .in(TimerRoleMenu::getRoleCode, roleCodes));
    }

    @Modifying
    @Query("UPDATE timer_role_menu SET is_deleted = 1, update_time = NOW() WHERE role_code = :roleCode AND is_deleted = 0")
    Mono<Long> softDeleteByRoleCode(String roleCode);

    @Modifying
    @Query("""
            UPDATE timer_role_menu SET is_deleted = 1, update_time = NOW()
            WHERE role_code = :roleCode AND menu_code IN (:menuCodes) AND is_deleted = 0
            """)
    Mono<Long> softDeleteByRoleCodeAndMenuCodeIn(String roleCode, Collection<String> menuCodes);
}
