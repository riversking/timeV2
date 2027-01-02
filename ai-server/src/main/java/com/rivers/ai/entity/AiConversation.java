package com.rivers.ai.entity;

import com.rivers.r2dbc.plus.annotation.LogicalDelete;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

@Data
@Table("ai_conversation")
public class AiConversation {

    @Id
    private Long id;

    private String userId;

    private String realm;

    private String title;

    private String model;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @LogicalDelete

    private Integer isDeleted;
}