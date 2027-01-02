package com.rivers.moment.repository;

import com.rivers.moment.entity.MomentImage;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Mono;

/**
 * <p>
 * 动态图片表 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-17
 */
public interface MomentImageRepository extends R2dbcPlusRepository<MomentImage> {

    /**
     * 随动态软删除：返回受影响行数
     */
    @Modifying
    @Query("""
            UPDATE moment_image SET is_deleted = 1, update_user = :userId, update_time = NOW()
            WHERE moment_id = :momentId AND is_deleted = 0
            """)
    Mono<Long> softDeleteByMomentId(long momentId, String userId);
}
