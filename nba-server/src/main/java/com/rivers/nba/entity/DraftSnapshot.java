package com.rivers.nba.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

@Data
@Table("draft_snapshot")
public class DraftSnapshot {

    @Id
    private Long id;

    private Integer season;

    private String section;

    private String payload;

    private LocalDateTime updateTime;
}