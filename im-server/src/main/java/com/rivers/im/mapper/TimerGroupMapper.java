package com.rivers.im.mapper;

import com.rivers.im.entity.TimerGroup;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

public interface TimerGroupMapper extends R2dbcPlusRepository<TimerGroup> {

    default Flux<TimerGroup> selectByIds(List<Long> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return Flux.empty();
        }
        return selectList(LambdaQuery.of(TimerGroup.class).in(TimerGroup::getId, groupIds));
    }

    @Modifying
    @Query("UPDATE timer_group SET " +
            "announcement = :announcement, " +
            "update_user = :userId " +
            "WHERE id = :groupId AND is_deleted = 0")
    Mono<Integer> updateAnnouncement(@Param("groupId") Long groupId,
                                     @Param("announcement") String announcement,
                                     @Param("userId") String userId);

}
