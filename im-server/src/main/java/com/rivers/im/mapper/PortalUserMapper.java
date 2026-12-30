package com.rivers.im.mapper;

import com.rivers.im.entity.PortalUser;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

import java.util.List;

public interface PortalUserMapper extends ReactiveCrudRepository<PortalUser, Long> {

    @Query("SELECT portal_user_id, username, avatar, nickname " +
            "FROM portal_user " +
            "WHERE portal_user_id IN (:userIds) AND is_deleted = 0")
    Flux<PortalUser> selectByPortalUserIds(List<String> userIds);
}
