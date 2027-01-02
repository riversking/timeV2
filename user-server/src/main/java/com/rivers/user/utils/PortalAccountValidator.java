package com.rivers.user.utils;

import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.regex.Pattern;

/**
 * 门户账号校验：用户名与密码规则（注册与后台创建共用）
 *
 * @author xx
 * @since 2026-11-06
 */
public final class PortalAccountValidator {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{2,31}$");
    private static final Pattern HAS_LETTER = Pattern.compile(".*[A-Za-z].*");
    private static final Pattern HAS_DIGIT = Pattern.compile(".*\\d.*");
    private static final int PASSWORD_MIN_LENGTH = 8;
    private static final int PASSWORD_MAX_LENGTH = 64;

    private PortalAccountValidator() {
    }

    /**
     * 校验账号信息，合法返回 null，否则返回提示语
     */
    public static @Nullable String validate(String username, String password) {
        if (StringUtils.isBlank(username) || !USERNAME_PATTERN.matcher(username).matches()) {
            return "用户名需为 3-32 位、字母开头，仅含字母/数字/下划线";
        }
        if (password == null
                || password.length() < PASSWORD_MIN_LENGTH
                || password.length() > PASSWORD_MAX_LENGTH) {
            return "密码长度需为 8-64 位";
        }
        if (!HAS_LETTER.matcher(password).matches() || !HAS_DIGIT.matcher(password).matches()) {
            return "密码需同时包含字母和数字";
        }
        return null;
    }
}
