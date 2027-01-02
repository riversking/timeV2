package com.rivers.user.entity;

import com.rivers.r2dbc.plus.annotation.LogicalDelete;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * C 端门户用户（与后台管理 timer_user 完全独立）
 *
 * @author xx
 * @since 2026-11-06
 */
@Data
@Table("portal_user")
public class PortalUserEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    private Long id;

    /**
     * 门户用户ID（对外身份标识，会话与业务数据使用该值）
     */
    private String portalUserId = "";

    /**
     * 登录名
     */
    private String username = "";

    /**
     * 密码哈希：SHA-256(salt + 原始密码) 的十六进制
     */
    private String password = "";

    /**
     * 密码盐
     */
    private String salt = "";

    private String nickname = "";

    private String phone = "";

    private String avatar = "";

    /**
     * 球衣号码 0-99；NULL 表示用户未选择（前端按用户ID派生展示）
     */
    private Integer jerseyNumber;

    /**
     * 0-正常，1-禁用
     */
    private String isDisable = "0";

    private LocalDateTime createTime = LocalDateTime.now();

    private LocalDateTime updateTime = LocalDateTime.now();

    @LogicalDelete

    private Integer isDeleted = 0;
}
