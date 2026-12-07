package com.rivers.moment.repository;

import com.rivers.moment.entity.MomentComment;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import org.springframework.data.r2dbc.repository.Query;
import reactor.core.publisher.Flux;

/**
 * <p>
 * 动态评论表 Repository（R2DBC）
 * </p>
 *
 * @author rivers
 * @since 2026-10-19
 */
public interface MomentCommentRepository extends R2dbcPlusRepository<MomentComment> {

    @Query("""
            SELECT * FROM moment_comment
            WHERE moment_id = :momentId AND parent_id > 0 AND is_deleted = 0
            ORDER BY id ASC
            """)
    Flux<MomentComment> findAllRepliesByMomentId(long momentId);
}
