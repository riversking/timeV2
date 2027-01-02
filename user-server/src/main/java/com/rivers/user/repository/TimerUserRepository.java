package com.rivers.user.repository;

import com.rivers.user.entity.TimerUser;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Collection;

/**
 * 用户表 Repository（R2DBC）
 */
public interface TimerUserRepository extends R2dbcPlusRepository<TimerUser> {

    default Mono<TimerUser> findByUserId(String userId) {
        return selectFirst(LambdaQuery.of(TimerUser.class).eq(TimerUser::getUserId, userId));
    }

    default Mono<Boolean> existsByUserId(String userId) {
        return selectCount(LambdaQuery.of(TimerUser.class).eq(TimerUser::getUserId, userId))
                .map(count -> count > 0);
    }

    default Flux<TimerUser> findByUserIds(Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Flux.empty();
        }
        return selectList(LambdaQuery.of(TimerUser.class).in(TimerUser::getUserId, userIds));
    }

    default Flux<TimerUser> findByUsernameContaining(String username) {
        return selectList(LambdaQuery.of(TimerUser.class).like(TimerUser::getUsername, username));
    }

    @Modifying
    @Query("""
            UPDATE timer_user SET username = :username, phone = :phone, mail = :mail,
            user_id = :userId, update_user = :updateUser, update_time = NOW()
            WHERE id = :id AND is_deleted = 0
            """)
    Mono<Long> updateUserInfo(long id, String username, String phone, String mail,
                              String userId, String updateUser);

    @Modifying
    @Query("""
            UPDATE timer_user SET is_disable = :isDisable, update_user = :updateUser, update_time = NOW()
            WHERE user_id = :userId AND is_deleted = 0
            """)
    Mono<Long> updateDisable(String userId, String isDisable, String updateUser);

    @Modifying
    @Query("""
            UPDATE timer_user SET password = :password, update_time = NOW()
            WHERE user_id = :userId AND is_deleted = 0
            """)
    Mono<Long> updatePassword(String userId, String password);

    /**
     * 非 PBKDF2 的历史口令（明文），供启动迁移转换为哈希
     */
    @Query("""
            SELECT * FROM timer_user WHERE is_deleted = 0
            AND password <> '' AND password NOT LIKE 'pbkdf2$%'
            """)
    Flux<TimerUser> findLegacyPasswordUsers();

    @Modifying
    @Query("UPDATE timer_user SET is_deleted = 1, update_time = NOW() WHERE user_id = :userId AND is_deleted = 0")
    Mono<Long> softDeleteByUserId(String userId);
}
