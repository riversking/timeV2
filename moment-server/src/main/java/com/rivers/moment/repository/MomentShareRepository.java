package com.rivers.moment.repository;

import com.rivers.moment.entity.MomentShare;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 动态分享表 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-21
 */
public interface MomentShareRepository extends R2dbcPlusRepository<MomentShare> {

    /**
     * 同一用户重复分享幂等：唯一键冲突时恢复记录并刷新分享时间
     */
    @Modifying
    @Query("""
            INSERT INTO moment_share (moment_id, user_id, user_name, create_user, create_time,
                                      update_user, update_time, is_deleted)
            VALUES (:momentId, :userId, :userName, :userId, NOW(), :userId, NOW(), 0)
            ON DUPLICATE KEY UPDATE is_deleted = 0,
                                    user_name = :userName,
                                    update_user = :userId,
                                    update_time = NOW()
            """)
    Mono<Long> upsert(long momentId, String userId, String userName);

}
