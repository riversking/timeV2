package com.rivers.ai.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

@Data
@Table("ai_skill_pref")
public class AiSkillPref {

    @Id
    private Long id;

    private String userId;

    private String skillKey;

    private Integer enabled;

    private LocalDateTime updateTime;
}