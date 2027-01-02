package com.rivers.ai.repository;

import com.rivers.ai.entity.AiSkillPref;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import com.rivers.r2dbc.plus.support.R2dbcPlusRepository;
import reactor.core.publisher.Mono;

public interface AiSkillPrefRepository extends R2dbcPlusRepository<AiSkillPref> {

    @Modifying
    @Query("INSERT INTO ai_skill_pref(user_id, skill_key, enabled, update_time)"
            + " VALUES(:userId, :skillKey, :enabled, NOW())"
            + " ON DUPLICATE KEY UPDATE enabled = :enabled, update_time = NOW()")
    Mono<Long> upsert(@Param("userId") String userId,
                      @Param("skillKey") String skillKey,
                      @Param("enabled") int enabled);
}