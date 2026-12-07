package com.rivers.r2dbc.plus.annotation;

import com.rivers.r2dbc.plus.support.R2dbcPlusSimpleRepository;
import org.springframework.core.annotation.AliasFor;
import org.springframework.data.r2dbc.repository.config.EnableR2dbcRepositories;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 以 {@link R2dbcPlusSimpleRepository} 为基类启用 Spring Data R2DBC 仓库扫描。
 * <p>
 * 与 {@code @EnableR2dbcRepositories} 互斥：加上本注解后 Boot 的仓库自动配置会失效，
 * 扫描范围由 {@link #basePackages()} 决定（默认取注解所在类的包）。
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@EnableR2dbcRepositories(repositoryBaseClass = R2dbcPlusSimpleRepository.class)
public @interface EnableR2dbcPlusRepositories {

    @AliasFor(annotation = EnableR2dbcRepositories.class, attribute = "basePackages")
    String[] basePackages() default {};

    @AliasFor(annotation = EnableR2dbcRepositories.class, attribute = "basePackageClasses")
    Class<?>[] basePackageClasses() default {};
}