package com.rivers.r2dbc.plus.query;

import com.rivers.r2dbc.plus.support.MappingContextEntityMetadata;
import org.junit.jupiter.api.Test;
import org.springframework.data.r2dbc.convert.MappingR2dbcConverter;
import org.springframework.data.r2dbc.dialect.MySqlDialect;
import org.springframework.data.r2dbc.mapping.R2dbcMappingContext;
import org.springframework.data.r2dbc.query.BoundCondition;
import org.springframework.data.r2dbc.query.QueryMapper;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.sql.Select;
import org.springframework.data.relational.core.sql.Table;
import org.springframework.data.relational.core.sql.render.SqlRenderer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证条件构造器传入的属性名会被 Spring Data 映射为 @Column 声明的列名。
 */
class QueryMappingTest {

    private static final R2dbcMappingContext CONTEXT = new R2dbcMappingContext();
    private static final Table TABLE = Table.create("demo_user");
    private static final QueryMapper MAPPER =
            new QueryMapper(MySqlDialect.INSTANCE, new MappingR2dbcConverter(CONTEXT));

    @Test
    void mapsPropertyNamesToMappedColumns() {
        Criteria criteria = LambdaQuery.of(DemoUser.class)
                .eq(DemoUser::getNickName, "tom")
                .toCriteria(new MappingContextEntityMetadata(CONTEXT));

        BoundCondition bound = MAPPER.getMappedObject(
                MySqlDialect.INSTANCE.getBindMarkersFactory().create(),
                criteria,
                TABLE,
                CONTEXT.getRequiredPersistentEntity(DemoUser.class));

        Select select = Select.builder()
                .select(TABLE.column("id"))
                .from(TABLE)
                .where(bound.getCondition())
                .build();

        String sql = SqlRenderer.create().render(select);
        assertThat(sql).contains("nick_name").doesNotContain("nickName");
    }
}