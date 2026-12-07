package com.rivers.r2dbc.plus.support;

import java.util.Optional;

/**
 * 实体属性元数据：校验属性存在性、定位逻辑删除属性。
 * <p>
 * 列名解析交给 Spring Data（{@code Criteria}/{@code Sort} 只接受属性名），
 * 以便保留 {@code @Column} 映射与类型提示。
 */
public interface EntityMetadata {

    void validateProperty(Class<?> entityType, String property);

    Optional<String> logicalDeleteProperty(Class<?> entityType);
}