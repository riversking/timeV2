package com.rivers.r2dbc.plus.query;

import com.rivers.r2dbc.plus.support.EntityMetadata;
import org.springframework.data.domain.Sort;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * MyBatis-Plus 风格的条件构造器，条件以属性名表达，列名由 Spring Data 映射。
 * <p>
 * 用法：
 * <pre>{@code
 * LambdaQuery.of(Moment.class)
 *         .eq(Moment::getUserId, userId)
 *         .inIfPresent(Moment::getId, ids)
 *         .orderByDesc(Moment::getCreateTime);
 * }</pre>
 * IfPresent 系列在值为 null、空白字符串或空集合时跳过；like 系列不做通配符转义。
 * 构建器非线程安全，构建完成后不要再修改。
 *
 * @param <T> 实体类型
 */
public final class LambdaQuery<T> {

    private final Class<T> entityType;
    private final List<Node> nodes = new ArrayList<>();
    private final List<OrderBy> orders = new ArrayList<>();
    private Junction nextJunction = Junction.AND;

    private LambdaQuery(Class<T> entityType) {
        this.entityType = Objects.requireNonNull(entityType, "entityType");
    }

    public static <T> LambdaQuery<T> of(Class<T> entityType) {
        return new LambdaQuery<>(entityType);
    }

    public Class<T> entityType() {
        return entityType;
    }

    /**
     * 下一个条件（或条件组）与前面的条件用 AND 连接，这是默认行为。
     */
    public LambdaQuery<T> and() {
        nextJunction = Junction.AND;
        return this;
    }

    /**
     * 下一个条件（或条件组）与前面的条件用 OR 连接。
     */
    public LambdaQuery<T> or() {
        nextJunction = Junction.OR;
        return this;
    }

    public LambdaQuery<T> eq(SFunction<T, ?> column, Object value) {
        return add(column, Op.EQ, requireValue(value));
    }

    public LambdaQuery<T> eqIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? eq(column, value) : this;
    }

    public LambdaQuery<T> ne(SFunction<T, ?> column, Object value) {
        return add(column, Op.NE, requireValue(value));
    }

    public LambdaQuery<T> neIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? ne(column, value) : this;
    }

    public LambdaQuery<T> gt(SFunction<T, ?> column, Object value) {
        return add(column, Op.GT, requireValue(value));
    }

    public LambdaQuery<T> gtIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? gt(column, value) : this;
    }

    public LambdaQuery<T> ge(SFunction<T, ?> column, Object value) {
        return add(column, Op.GE, requireValue(value));
    }

    public LambdaQuery<T> geIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? ge(column, value) : this;
    }

    public LambdaQuery<T> lt(SFunction<T, ?> column, Object value) {
        return add(column, Op.LT, requireValue(value));
    }

    public LambdaQuery<T> ltIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? lt(column, value) : this;
    }

    public LambdaQuery<T> le(SFunction<T, ?> column, Object value) {
        return add(column, Op.LE, requireValue(value));
    }

    public LambdaQuery<T> leIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? le(column, value) : this;
    }

    public LambdaQuery<T> like(SFunction<T, ?> column, Object value) {
        return add(column, Op.LIKE, "%" + requireValue(value) + "%");
    }

    public LambdaQuery<T> likeIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? like(column, value) : this;
    }

    public LambdaQuery<T> likeRight(SFunction<T, ?> column, Object value) {
        return add(column, Op.LIKE, requireValue(value) + "%");
    }

    public LambdaQuery<T> likeRightIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? likeRight(column, value) : this;
    }

    public LambdaQuery<T> likeLeft(SFunction<T, ?> column, Object value) {
        return add(column, Op.LIKE, "%" + requireValue(value));
    }

    public LambdaQuery<T> likeLeftIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? likeLeft(column, value) : this;
    }

    public LambdaQuery<T> notLike(SFunction<T, ?> column, Object value) {
        return add(column, Op.NOT_LIKE, "%" + requireValue(value) + "%");
    }

    public LambdaQuery<T> notLikeIfPresent(SFunction<T, ?> column, Object value) {
        return present(value) ? notLike(column, value) : this;
    }

    /**
     * 空集合视为调用错误直接抛异常，避免静默退化为全表查询。
     */
    public LambdaQuery<T> in(SFunction<T, ?> column, Collection<?> values) {
        Objects.requireNonNull(values, "values");
        if (values.isEmpty()) {
            throw new IllegalArgumentException("in 条件集合不能为空；可选集合请使用 inIfPresent");
        }
        return add(column, Op.IN, new ArrayList<>(values));
    }

    /**
     * 集合为 null 或空时跳过该条件（与 MyBatis-Plus 的 IfPresent 语义一致）。
     */
    public LambdaQuery<T> inIfPresent(SFunction<T, ?> column, Collection<?> values) {
        return values == null || values.isEmpty() ? this : in(column, values);
    }

    public LambdaQuery<T> notIn(SFunction<T, ?> column, Collection<?> values) {
        Objects.requireNonNull(values, "values");
        if (values.isEmpty()) {
            throw new IllegalArgumentException("notIn 条件集合不能为空；可选集合请使用 notInIfPresent");
        }
        return add(column, Op.NOT_IN, new ArrayList<>(values));
    }

    public LambdaQuery<T> notInIfPresent(SFunction<T, ?> column, Collection<?> values) {
        return values == null || values.isEmpty() ? this : notIn(column, values);
    }

    public LambdaQuery<T> between(SFunction<T, ?> column, Object from, Object to) {
        return add(column, Op.BETWEEN, new Between(requireValue(from), requireValue(to)));
    }

    public LambdaQuery<T> betweenIfPresent(SFunction<T, ?> column, Object from, Object to) {
        return present(from) && present(to) ? between(column, from, to) : this;
    }

    public LambdaQuery<T> isNull(SFunction<T, ?> column) {
        return add(column, Op.IS_NULL, null);
    }

    public LambdaQuery<T> isNotNull(SFunction<T, ?> column) {
        return add(column, Op.IS_NOT_NULL, null);
    }

    public LambdaQuery<T> and(Consumer<LambdaQuery<T>> nested) {
        nextJunction = Junction.AND;
        return group(nested);
    }

    public LambdaQuery<T> or(Consumer<LambdaQuery<T>> nested) {
        nextJunction = Junction.OR;
        return group(nested);
    }

    public LambdaQuery<T> orderByAsc(SFunction<T, ?> column) {
        return orderBy(column, true);
    }

    public LambdaQuery<T> orderByDesc(SFunction<T, ?> column) {
        return orderBy(column, false);
    }

    public LambdaQuery<T> orderBy(SFunction<T, ?> column, boolean ascending) {
        orders.add(new OrderBy(LambdaUtils.propertyName(column), ascending));
        return this;
    }

    /**
     * 生成查询条件；无条件时返回 {@link Criteria#empty()}。
     */
    public Criteria toCriteria(EntityMetadata metadata) {
        Objects.requireNonNull(metadata, "metadata");
        Criteria result = null;
        for (Node node : nodes) {
            Criteria criteria = node.toCriteria(entityType, metadata);
            if (result == null) {
                result = criteria;
            } else {
                result = node.junction() == Junction.OR ? result.or(criteria) : result.and(criteria);
            }
        }
        return result == null ? Criteria.empty() : result;
    }

    public Sort toSort(EntityMetadata metadata) {
        Objects.requireNonNull(metadata, "metadata");
        if (orders.isEmpty()) {
            return Sort.unsorted();
        }
        List<Sort.Order> sortOrders = new ArrayList<>(orders.size());
        for (OrderBy order : orders) {
            metadata.validateProperty(entityType, order.property());
            sortOrders.add(new Sort.Order(
                    order.ascending() ? Sort.Direction.ASC : Sort.Direction.DESC, order.property()));
        }
        return Sort.by(sortOrders);
    }

    private LambdaQuery<T> add(SFunction<T, ?> column, Op op, Object value) {
        nodes.add(new SimpleNode(nextJunction, LambdaUtils.propertyName(column), op, value));
        nextJunction = Junction.AND;
        return this;
    }

    private LambdaQuery<T> group(Consumer<LambdaQuery<T>> nested) {
        Objects.requireNonNull(nested, "nested");
        LambdaQuery<T> child = new LambdaQuery<>(entityType);
        nested.accept(child);
        if (!child.nodes.isEmpty()) {
            nodes.add(new GroupNode(nextJunction, child));
        }
        nextJunction = Junction.AND;
        return this;
    }

    private static Object requireValue(Object value) {
        return Objects.requireNonNull(value, "value 不能为 null；判空请使用 isNull/isNotNull");
    }

    private static boolean present(Object value) {
        return value instanceof CharSequence text ? StringUtils.hasText(text) : value != null;
    }

    private enum Junction {
        AND, OR
    }

    private enum Op {
        EQ, NE, GT, GE, LT, LE,
        LIKE, NOT_LIKE,
        IN, NOT_IN,
        BETWEEN, IS_NULL, IS_NOT_NULL
    }

    private record Between(Object from, Object to) {
    }

    private record OrderBy(String property, boolean ascending) {
    }

    private sealed interface Node permits SimpleNode, GroupNode {

        Junction junction();

        Criteria toCriteria(Class<?> entityType, EntityMetadata metadata);
    }

    private record SimpleNode(Junction junction, String property, Op op, Object value) implements Node {

        @Override
        public Criteria toCriteria(Class<?> entityType, EntityMetadata metadata) {
            metadata.validateProperty(entityType, property);
            Criteria.CriteriaStep step = Criteria.where(property);
            return switch (op) {
                case EQ -> step.is(value);
                case NE -> step.not(value);
                case GT -> step.greaterThan(value);
                case GE -> step.greaterThanOrEquals(value);
                case LT -> step.lessThan(value);
                case LE -> step.lessThanOrEquals(value);
                case LIKE -> step.like(value);
                case NOT_LIKE -> step.notLike(value);
                case IN -> step.in((Collection<?>) value);
                case NOT_IN -> step.notIn((Collection<?>) value);
                case BETWEEN -> {
                    Between between = (Between) value;
                    yield step.between(between.from(), between.to());
                }
                case IS_NULL -> step.isNull();
                case IS_NOT_NULL -> step.isNotNull();
            };
        }
    }

    private record GroupNode(Junction junction, LambdaQuery<?> nested) implements Node {

        @Override
        public Criteria toCriteria(Class<?> entityType, EntityMetadata metadata) {
            return nested.toCriteria(metadata);
        }
    }
}