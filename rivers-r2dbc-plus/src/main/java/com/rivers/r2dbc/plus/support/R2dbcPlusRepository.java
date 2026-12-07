package com.rivers.r2dbc.plus.support;

import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 在 {@link ReactiveCrudRepository} 之上提供条件构造与受限分页。
 */
@NoRepositoryBean
public interface R2dbcPlusRepository<T> extends ReactiveCrudRepository<T, Long> {

    Mono<T> selectOne(LambdaQuery<T> query);

    Mono<T> selectFirst(LambdaQuery<T> query);

    /**
     * 无条件数量限制，只用于结果集天然有界的查询；列表/分页场景请使用 {@link #selectPage}。
     */
    Flux<T> selectList(LambdaQuery<T> query);

    Mono<Long> selectCount(LambdaQuery<T> query);

    /**
     * 页码最小 1，页大小默认 20 且不超过 100。
     */
    Mono<PageResult<T>> selectPage(LambdaQuery<T> query, int page, int size);
}