package com.rivers.r2dbc.plus.support;

import com.rivers.r2dbc.plus.query.LambdaQuery;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.convert.R2dbcConverter;
import org.springframework.data.r2dbc.core.R2dbcEntityOperations;
import org.springframework.data.r2dbc.core.ReactiveSelectOperation.TerminatingSelect;
import org.springframework.data.r2dbc.repository.support.SimpleR2dbcRepository;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;
import org.springframework.data.relational.repository.query.RelationalEntityInformation;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;

/**
 * 仓库基类：条件查询、受限分页、逻辑删除过滤。
 * <p>
 * 逻辑删除只作用于本类生成的条件；手写 {@code @Query} 不受影响。
 */
public class R2dbcPlusSimpleRepository<T> extends SimpleR2dbcRepository<T, Long>
        implements R2dbcPlusRepository<T> {

    private final Class<T> entityType;
    private final R2dbcEntityOperations entityOperations;
    private final EntityMetadata metadata;

    public R2dbcPlusSimpleRepository(RelationalEntityInformation<T, Long> entity,
                                     R2dbcEntityOperations entityOperations,
                                     R2dbcConverter converter) {
        super(entity, entityOperations, converter);
        this.entityType = entity.getJavaType();
        this.entityOperations = entityOperations;
        this.metadata = new MappingContextEntityMetadata(converter.getMappingContext());
    }

    @Override
    public Mono<T> selectOne(LambdaQuery<T> query) {
        return select(query, true).one();
    }

    @Override
    public Mono<T> selectFirst(LambdaQuery<T> query) {
        return select(query, true).first();
    }

    @Override
    public Flux<T> selectList(LambdaQuery<T> query) {
        return select(query, true).all();
    }

    @Override
    public Mono<Long> selectCount(LambdaQuery<T> query) {
        return select(query, false).count();
    }

    @Override
    public Mono<PageResult<T>> selectPage(LambdaQuery<T> query, int page, int size) {
        PageParams params = PageParams.of(page, size);
        Query pageQuery = toQuery(query, true)
                .limit(params.size())
                .offset(params.offset());

        Mono<List<T>> records = entityOperations.select(entityType).matching(pageQuery).all().collectList();
        Mono<Long> total = select(query, false).count();
        return records.zipWith(total, (rows, count) ->
                new PageResult<>(rows, count, params.page(), params.size()));
    }

    private TerminatingSelect<T> select(LambdaQuery<T> query, boolean sorted) {
        return entityOperations.select(entityType).matching(toQuery(query, sorted));
    }

    private Query toQuery(LambdaQuery<T> query, boolean sorted) {
        Criteria criteria = query == null ? Criteria.empty() : query.toCriteria(metadata);
        Optional<String> logicalDelete = metadata.logicalDeleteProperty(entityType);
        if (logicalDelete.isPresent()) {
            Criteria active = Criteria.where(logicalDelete.get()).is(0);
            criteria = criteria.isEmpty() ? active : criteria.and(active);
        }

        Query result = criteria.isEmpty() ? Query.empty() : Query.query(criteria);
        if (sorted && query != null) {
            Sort sort = query.toSort(metadata);
            if (sort.isSorted()) {
                result = result.sort(sort);
            }
        }
        return result;
    }
}