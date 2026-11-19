package com.rivers.user.repository;

import com.rivers.user.entity.PortalUserEntity;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * C 端门户用户 Repository（R2DBC）
 *
 * @author xx
 * @since 2026-11-06
 */
public interface PortalUserRepository extends ReactiveCrudRepository<PortalUserEntity, Long> {

    Mono<PortalUserEntity> findByUsernameAndIsDeleted(String username, Integer isDeleted);

    Mono<PortalUserEntity> findByPortalUserIdAndIsDeleted(String portalUserId, Integer isDeleted);

    Mono<Boolean> existsByUsernameAndIsDeleted(String username, Integer isDeleted);

    @Query("""
            SELECT COUNT(*) FROM portal_user WHERE is_deleted = 0
            AND (:username = '' OR username LIKE CONCAT('%', :username, '%'))
            AND (:nickname = '' OR nickname LIKE CONCAT('%', :nickname, '%'))
            """)
    Mono<Long> countByFilter(String username, String nickname);

    @Query("""
            SELECT * FROM portal_user WHERE is_deleted = 0
            AND (:username = '' OR username LIKE CONCAT('%', :username, '%'))
            AND (:nickname = '' OR nickname LIKE CONCAT('%', :nickname, '%'))
            ORDER BY id DESC LIMIT :limit OFFSET :offset
            """)
    Flux<PortalUserEntity> pageByFilter(String username, String nickname, int limit, long offset);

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

    /**
     * 发现用户：仅正常状态、未删除、排除自己，支持用户名/昵称关键字
     */
    @Query("""
            SELECT COUNT(*) FROM portal_user WHERE is_deleted = 0 AND is_disable = '0'
            AND portal_user_id <> :excludeUserId
            AND (:keyword = '' OR username LIKE CONCAT('%', :keyword, '%')
                 OR nickname LIKE CONCAT('%', :keyword, '%'))
            """)
    Mono<Long> countDiscover(String excludeUserId, String keyword);

    @Query("""
            SELECT * FROM portal_user WHERE is_deleted = 0 AND is_disable = '0'
            AND portal_user_id <> :excludeUserId
            AND (:keyword = '' OR username LIKE CONCAT('%', :keyword, '%')
                 OR nickname LIKE CONCAT('%', :keyword, '%'))
            ORDER BY id DESC LIMIT :limit OFFSET :offset
            """)
    Flux<PortalUserEntity> pageDiscover(String excludeUserId, String keyword, int limit, long offset);
}