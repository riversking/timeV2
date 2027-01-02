package com.rivers.im.entity;

import com.rivers.r2dbc.plus.annotation.LogicalDelete;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 门户用户（C 端）只读视图：IM 展示好友/群成员名称与头像时兜底查询
 */
@Getter
@Setter
@Table("portal_user")
public class PortalUser {

    @org.springframework.data.annotation.Id
    private Long id;

    @Column("portal_user_id")
    private String portalUserId;

    @Column("username")
    private String username;

    @Column("nickname")
    private String nickname;

    @Column("avatar")
    private String avatar;

    @Column("is_deleted")
    @LogicalDelete
    private Integer isDeleted;
}
