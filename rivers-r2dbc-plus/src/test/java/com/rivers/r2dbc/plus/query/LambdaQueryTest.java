package com.rivers.r2dbc.plus.query;

import com.rivers.r2dbc.plus.support.EntityMetadata;
import com.rivers.r2dbc.plus.support.MappingContextEntityMetadata;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.mapping.R2dbcMappingContext;
import org.springframework.data.relational.core.query.Criteria;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LambdaQueryTest {

    private static EntityMetadata metadata;

    @BeforeAll
    static void setUp() {
        metadata = new MappingContextEntityMetadata(new R2dbcMappingContext());
    }

    @Test
    void resolvesBeanPropertiesFromMethodReferences() {
        assertThat(LambdaUtils.propertyName(DemoUser::getNickName)).isEqualTo("nickName");
        assertThat(LambdaUtils.propertyName(DemoUser::isActive)).isEqualTo("active");
        assertThat(LambdaUtils.propertyName(DemoUser::getIsDeleted)).isEqualTo("isDeleted");
    }

    @Test
    void buildsAndOrGroups() {
        Criteria criteria = LambdaQuery.of(DemoUser.class)
                .eq(DemoUser::getNickName, "tom")
                .gt(DemoUser::getAge, 18)
                .or(nested -> nested.eq(DemoUser::getAge, 30).eq(DemoUser::getNickName, "jerry"))
                .toCriteria(metadata);

        String sql = criteria.toString();
        assertThat(sql)
                .contains("nickName = 'tom'")
                .contains("age > 18")
                .contains("age = 30")
                .contains("nickName = 'jerry'");
        assertThat(sql.indexOf(" OR ")).isGreaterThan(sql.indexOf("age > 18"));
    }

    @Test
    void rendersInBetweenAndNullConditions() {
        Criteria criteria = LambdaQuery.of(DemoUser.class)
                .in(DemoUser::getId, List.of(1L, 2L))
                .between(DemoUser::getAge, 18, 40)
                .isNotNull(DemoUser::getNickName)
                .toCriteria(metadata);

        assertThat(criteria.toString())
                .contains("id IN (1, 2)")
                .contains("age BETWEEN 18 AND 40")
                .contains("nickName IS NOT NULL");
    }

    @Test
    void skipsIfPresentConditionsForNullBlankAndEmptyCollections() {
        Criteria criteria = LambdaQuery.of(DemoUser.class)
                .eqIfPresent(DemoUser::getNickName, null)
                .eqIfPresent(DemoUser::getNickName, "  ")
                .inIfPresent(DemoUser::getId, List.of())
                .toCriteria(metadata);

        assertThat(criteria.isEmpty()).isTrue();
    }

    @Test
    void rejectsEmptyInCondition() {
        LambdaQuery<DemoUser> query = LambdaQuery.of(DemoUser.class);
        assertThatThrownBy(() -> query.in(DemoUser::getId, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("in 条件集合不能为空");
    }

    @Test
    void rejectsNullValueForEquality() {
        LambdaQuery<DemoUser> query = LambdaQuery.of(DemoUser.class);
        assertThatThrownBy(() -> query.eq(DemoUser::getNickName, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("isNull");
    }

    @Test
    void rejectsNonMethodReference() {
        SFunction<DemoUser, Object> lambda = user -> user.getNickName();
        assertThatThrownBy(() -> LambdaUtils.propertyName(lambda))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("方法引用");
    }

    @Test
    void rejectsUnknownProperty() {
        assertThatThrownBy(() -> metadata.validateProperty(DemoUser.class, "missing"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("missing")
                .hasMessageContaining("DemoUser");
    }

    @Test
    void buildsSortByPropertyName() {
        Sort sort = LambdaQuery.of(DemoUser.class)
                .orderByDesc(DemoUser::getCreateTime)
                .orderByAsc(DemoUser::getId)
                .toSort(metadata);

        assertThat(sort.getOrderFor("createTime")).isNotNull();
        assertThat(sort.getOrderFor("createTime").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(sort.getOrderFor("id")).isNotNull();
        assertThat(sort.getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void exposesLogicalDeleteProperty() {
        assertThat(metadata.logicalDeleteProperty(DemoUser.class)).contains("isDeleted");
    }
}