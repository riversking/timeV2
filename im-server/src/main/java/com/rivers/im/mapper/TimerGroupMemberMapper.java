package com.rivers.im.mapper;

import com.rivers.im.entity.TimerGroupMember;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface TimerGroupMemberMapper extends R2dbcPlusRepository<TimerGroupMember> {

    /** 群消息推送等内部扇出场景使用：流式返回全部成员，不用于接口列表 */
    default Flux<TimerGroupMember> selectByGroupId(Long groupId) {
        return selectList(LambdaQuery.of(TimerGroupMember.class)
                .eq(TimerGroupMember::getGroupId, groupId));
    }

    default Flux<Long> selectGroupIdsByUserId(String userId) {
        return selectList(LambdaQuery.of(TimerGroupMember.class)
                        .eq(TimerGroupMember::getUserId, userId))
                .map(TimerGroupMember::getGroupId);
    }

    default Mono<TimerGroupMember> selectByGroupIdAndUserId(Long groupId, String userId) {
        return selectFirst(LambdaQuery.of(TimerGroupMember.class)
                .eq(TimerGroupMember::getGroupId, groupId)
                .eq(TimerGroupMember::getUserId, userId));
    }

    @Modifying
    @Query("UPDATE timer_group_member SET " +
            "is_deleted = 1, " +
            "update_user = :operator " +
            "WHERE group_id = :groupId " +
            "  AND user_id = :userId " +
            "AND is_deleted = 0")
    Mono<Integer> deleteMember(@Param("groupId") Long groupId,
                                   @Param("userId") String userId,
                                   @Param("operator") String operator);

    @Modifying
    @Query("UPDATE timer_group_member SET " +
            " is_deleted = 1," +
            " update_user = :operator " +
            "WHERE group_id = :groupId " +
            "  AND is_deleted = 0")
    Mono<Integer> deleteAllMembers(@Param("groupId") Long groupId,
                                       @Param("operator") String operator);

    default Mono<Integer> selectMembersCount(Long groupId) {
        return selectCount(LambdaQuery.of(TimerGroupMember.class)
                .eq(TimerGroupMember::getGroupId, groupId))
                .map(Math::toIntExact);
    }

    /**
     * 幂等写入群成员：(group_id, user_id) 唯一约束 + upsert。
     * 已软删成员（退出/被踢）重复邀请时复活（is_deleted 置 0）。
     */
    @Modifying
    @Query("""
            INSERT INTO timer_group_member
                (group_id, user_id, role, nickname, joined_at, create_user, update_user, is_deleted)
            VALUES (:groupId, :userId, :role, :nickname, NOW(), :createUser, :updateUser, 0)
            ON DUPLICATE KEY UPDATE is_deleted = 0, role = :role, update_user = :updateUser
            """)
    Mono<Integer> upsertMember(@Param("groupId") Long groupId,
                               @Param("userId") String userId,
                               @Param("role") Integer role,
                               @Param("nickname") String nickname,
                               @Param("createUser") String createUser,
                               @Param("updateUser") String updateUser);
}
