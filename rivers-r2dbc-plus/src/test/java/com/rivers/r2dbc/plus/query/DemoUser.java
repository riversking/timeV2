package com.rivers.r2dbc.plus.query;

import com.rivers.r2dbc.plus.annotation.LogicalDelete;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

@Table("demo_user")
public class DemoUser {

    @Id
    private Long id;

    @Column("nick_name")
    private String nickName;

    private Integer age;

    private LocalDateTime createTime;

    private boolean active;

    @LogicalDelete
    @Column("is_deleted")
    private Integer isDeleted;

    public Long getId() {
        return id;
    }

    public String getNickName() {
        return nickName;
    }

    public Integer getAge() {
        return age;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public boolean isActive() {
        return active;
    }

    public Integer getIsDeleted() {
        return isDeleted;
    }
}