package com.rivers.r2dbc.plus.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记逻辑删除字段（0 = 未删除）。
 * <p>
 * 仅对 {@code R2dbcPlusSimpleRepository} 生成的条件查询生效；
 * 手写 {@code @Query} 不会被拦截，仍需自行带上该谓词。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface LogicalDelete {
}