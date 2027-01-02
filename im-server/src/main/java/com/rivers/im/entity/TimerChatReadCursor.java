package com.rivers.im.entity;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

@Getter
@Setter
@Table("timer_chat_read_cursor")
public class TimerChatReadCursor {

    @Id
    private Long id;

    @Column("user_id")
    private String userId;

    @Column("chat_type")
    private String chatType;

    @Column("target_id")
    private String targetId;

    @Column("last_read_message_id")
    private Long lastReadMessageId;

    @Column("create_time")
    private LocalDateTime createTime;

    @Column("update_time")
    private LocalDateTime updateTime;
}
