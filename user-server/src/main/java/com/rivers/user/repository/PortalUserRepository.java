package com.rivers.user.repository;

import com.rivers.user.entity.PortalUserEntity;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * C 端门户用户 Repository（R2DBC）
 *
 * @author xx
 * @since 2026-11-06
 */
public interface PortalUserRepository extends R2dbcPlusRepository<PortalUserEntity> {

    default Mono<PortalUserEntity> findByUsername(String username) {
        return selectFirst(LambdaQuery.of(PortalUserEntity.class)
                .eq(PortalUserEntity::getUsername, username));
    }

    default Mono<PortalUserEntity> findByPortalUserId(String portalUserId) {
        return selectFirst(LambdaQuery.of(PortalUserEntity.class)
                .eq(PortalUserEntity::getPortalUserId, portalUserId));
    }

    default Mono<Boolean> existsByUsername(String username) {
        return selectCount(LambdaQuery.of(PortalUserEntity.class)
                .eq(PortalUserEntity::getUsername, username))
                .map(count -> count > 0);
    }

    @Modifying
    @Query("""
            UPDATE portal_user SET is_disable = :isDisable, update_time = NOW()
            WHERE id = :id AND is_deleted = 0
            """)
    Mono<Long> updateDisable(long id, String isDisable);

    @Modifying
    @Query("""
            UPDATE portal_user SET jersey_number = :jerseyNumber, update_time = NOW()
            WHERE portal_user_id = :portalUserId AND is_deleted = 0
            """)
    Mono<Long> updateJerseyNumber(String portalUserId, int jerseyNumber);

    @Modifying
    @Query("""
            UPDATE portal_user SET salt = :salt, password = :password, update_time = NOW()
            WHERE portal_user_id = :portalUserId AND is_deleted = 0
            """)
    Mono<Long> updatePassword(String portalUserId, String salt, String password);

}