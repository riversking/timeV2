package com.rivers.im.mapper;

import com.rivers.im.entity.TimerUser;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;

import java.util.List;

public interface TimerUserMapper extends R2dbcPlusRepository<TimerUser> {

    default Flux<TimerUser> selectByUserIds(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Flux.empty();
        }
        return selectList(LambdaQuery.of(TimerUser.class).in(TimerUser::getUserId, userIds));
    }
}
