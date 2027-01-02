package com.rivers.user.repository;

import com.rivers.user.entity.TimerMenu;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;

/**
 * 菜单表 Repository（R2DBC）
 */
public interface TimerMenuRepository extends R2dbcPlusRepository<TimerMenu> {

    default Mono<TimerMenu> findByMenuCode(String menuCode) {
        return selectFirst(LambdaQuery.of(TimerMenu.class).eq(TimerMenu::getMenuCode, menuCode));
    }

    default Mono<Boolean> existsByMenuCode(String menuCode) {
        return selectCount(LambdaQuery.of(TimerMenu.class).eq(TimerMenu::getMenuCode, menuCode))
                .map(count -> count > 0);
    }

    default Flux<TimerMenu> findByMenuCodeIn(Collection<String> menuCodes) {
        if (menuCodes == null || menuCodes.isEmpty()) {
            return Flux.empty();
        }
        return selectList(LambdaQuery.of(TimerMenu.class).in(TimerMenu::getMenuCode, menuCodes));
    }

    default Flux<TimerMenu> findAllActive() {
        return selectList(LambdaQuery.of(TimerMenu.class));
    }

    /**
     * 门户菜单：归属=门户 + 启用 + 已配置路由，按排序号升序
     */
    default Flux<TimerMenu> findPortalMenus(int menuScope, int status) {
        return selectList(LambdaQuery.of(TimerMenu.class)
                .eq(TimerMenu::getMenuScope, menuScope)
                .eq(TimerMenu::getStatus, status)
                .isNotNull(TimerMenu::getRoutePath)
                .ne(TimerMenu::getRoutePath, "")
                .orderByAsc(TimerMenu::getSortOrder));
    }

    @Modifying
    @Query("""
            UPDATE timer_menu SET menu_code = :menuCode, menu_name = :menuName, menu_type = :menuType,
            menu_scope = :menuScope, icon = :icon, parent_id = :parentId, route_path = :routePath,
            permission_code = :permissionCode, component = :component, sort_order = :sortOrder,
            update_user = :updateUser, update_time = NOW()
            WHERE id = :id AND is_deleted = 0
            """)
    Mono<Long> updateMenu(long id, String menuCode, String menuName, int menuType, int menuScope,
                          String icon, long parentId, String routePath, String permissionCode,
                          String component, int sortOrder, String updateUser);

    @Modifying
    @Query("UPDATE timer_menu SET is_deleted = 1, update_time = NOW() WHERE menu_code = :menuCode AND is_deleted = 0")
    Mono<Long> softDeleteByMenuCode(String menuCode);

    @Modifying
    @Query("""
            UPDATE timer_menu SET is_deleted = 1, update_time = NOW()
            WHERE menu_code IN (:menuCodes) AND is_deleted = 0
            """)
    Mono<Long> softDeleteByMenuCodeIn(Collection<String> menuCodes);
}
