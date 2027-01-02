package com.rivers.im.mapper;

import com.rivers.im.entity.TimerFriend;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;

public interface TimerFriendMapper extends R2dbcPlusRepository<TimerFriend> {

    default Flux<TimerFriend> selectAllFriendsByUserId(String userId) {
        return selectList(LambdaQuery.of(TimerFriend.class).eq(TimerFriend::getUserId, userId));
    }
}
