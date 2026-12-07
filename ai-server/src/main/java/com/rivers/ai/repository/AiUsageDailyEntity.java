package com.rivers.ai.repository;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Table("ai_usage_daily")
public class AiUsageDailyEntity {

    @Id
    private String userId;

    private LocalDate statDate;

    private Integer requests;

    private Long tokensIn;

    private Long tokensOut;

    private LocalDateTime updateTime;
}