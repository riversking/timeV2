package com.rivers.im.mapper;

import com.rivers.im.entity.PortalUser;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;

import java.util.List;

public interface PortalUserMapper extends R2dbcPlusRepository<PortalUser> {

    default Flux<PortalUser> selectByPortalUserIds(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Flux.empty();
        }
        return selectList(LambdaQuery.of(PortalUser.class)
                .in(PortalUser::getPortalUserId, userIds));
    }
}
