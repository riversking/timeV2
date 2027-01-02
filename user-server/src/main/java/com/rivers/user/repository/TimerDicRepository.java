package com.rivers.user.repository;

import com.rivers.user.entity.TimerDic;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 字典表 Repository（R2DBC）
 */
public interface TimerDicRepository extends R2dbcPlusRepository<TimerDic> {

    default Mono<TimerDic> findByDicKey(String dicKey) {
        return selectFirst(LambdaQuery.of(TimerDic.class).eq(TimerDic::getDicKey, dicKey));
    }

    default Mono<Boolean> existsByDicKey(String dicKey) {
        return selectCount(LambdaQuery.of(TimerDic.class).eq(TimerDic::getDicKey, dicKey))
                .map(count -> count > 0);
    }

    default Flux<TimerDic> findAllActiveOrderBySort() {
        return selectList(LambdaQuery.of(TimerDic.class).orderByAsc(TimerDic::getSort));
    }

    default Flux<TimerDic> findByParentIdOrderBySort(Long parentId) {
        return selectList(LambdaQuery.of(TimerDic.class)
                .eq(TimerDic::getParentId, parentId)
                .orderByAsc(TimerDic::getSort));
    }

    @Modifying
    @Query("""
            UPDATE timer_dic SET dic_key = :dicKey, dic_value = :dicValue, dic_desc = :dicDesc,
            parent_id = :parentId, sort = :sort, update_user = :updateUser, update_time = NOW()
            WHERE id = :id AND is_deleted = 0
            """)
    Mono<Long> updateDic(long id, String dicKey, String dicValue, String dicDesc,
                         long parentId, int sort, String updateUser);

    @Modifying
    @Query("UPDATE timer_dic SET is_deleted = 1, update_time = NOW() WHERE id = :id AND is_deleted = 0")
    Mono<Long> softDeleteById(long id);
}
