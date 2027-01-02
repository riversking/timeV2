package com.rivers.ai.entity;

import com.rivers.r2dbc.plus.annotation.LogicalDelete;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

@Data
@Table("ai_message")
public class AiMessage {

    @Id
    private Long id;

    private Long conversationId;

    private String role;

    private String content;

    private Integer tokenIn;

    private Integer tokenOut;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @LogicalDelete

    private Integer isDeleted;
}