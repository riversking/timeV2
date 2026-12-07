package com.rivers.r2dbc.plus.support;

import com.rivers.r2dbc.plus.annotation.LogicalDelete;
import org.springframework.data.mapping.context.MappingContext;
import org.springframework.data.relational.core.mapping.RelationalPersistentEntity;
import org.springframework.data.relational.core.mapping.RelationalPersistentProperty;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基于 Spring Data 映射上下文的元数据实现，属性集合与逻辑删除列按实体类型缓存。
 */
public final class MappingContextEntityMetadata implements EntityMetadata {

    private final MappingContext<? extends RelationalPersistentEntity<?>, ? extends RelationalPersistentProperty>
            mappingContext;
    private final Map<Class<?>, Set<String>> propertyCache = new ConcurrentHashMap<>();
    private final Map<Class<?>, Optional<String>> logicalDeleteCache = new ConcurrentHashMap<>();

    public MappingContextEntityMetadata(
            MappingContext<? extends RelationalPersistentEntity<?>, ? extends RelationalPersistentProperty>
                    mappingContext) {
        this.mappingContext = Objects.requireNonNull(mappingContext, "mappingContext");
    }

    @Override
    public void validateProperty(Class<?> entityType, String property) {
        if (!propertyCache.computeIfAbsent(entityType, this::resolveProperties).contains(property)) {
            throw new IllegalArgumentException("属性 " + property + " 不属于实体 " + entityType.getName());
        }
    }

    @Override
    public Optional<String> logicalDeleteProperty(Class<?> entityType) {
        return logicalDeleteCache.computeIfAbsent(entityType, type -> {
            for (RelationalPersistentProperty property : mappingContext.getRequiredPersistentEntity(type)) {
                if (property.isAnnotationPresent(LogicalDelete.class)) {
                    return Optional.of(property.getName());
                }
            }
            return Optional.empty();
        });
    }

    private Set<String> resolveProperties(Class<?> entityType) {
        Set<String> properties = new HashSet<>();
        for (RelationalPersistentProperty property : mappingContext.getRequiredPersistentEntity(entityType)) {
            properties.add(property.getName());
        }
        return Set.copyOf(properties);
    }
}