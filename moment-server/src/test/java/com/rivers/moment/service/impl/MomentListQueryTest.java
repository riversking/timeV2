package com.rivers.moment.service.impl;

import com.rivers.moment.entity.Moment;
import com.rivers.r2dbc.plus.query.LambdaQuery;
import com.rivers.r2dbc.plus.support.EntityMetadata;
import com.rivers.r2dbc.plus.support.MappingContextEntityMetadata;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.mapping.R2dbcMappingContext;

import static org.assertj.core.api.Assertions.assertThat;

class MomentListQueryTest {

    private static final EntityMetadata METADATA =
            new MappingContextEntityMetadata(new R2dbcMappingContext());

    @Test
    void anonymousOnlySeesPublished() {
        String sql = MomentServiceImpl.buildListQuery("", "", 0).toCriteria(METADATA).toString();

        assertThat(sql)
                .contains("status = 'PUBLISHED'")
                .doesNotContain("userId")
                .contains("teamId = 0");
    }

    @Test
    void viewerAlsoSeesOwnUnpublished() {
        String sql = MomentServiceImpl.buildListQuery("", "u1", 0).toCriteria(METADATA).toString();

        assertThat(sql)
                .contains("status = 'PUBLISHED'")
                .contains("userId = 'u1'")
                .contains(" OR ");
    }

    @Test
    void filtersByAuthorWhenPresent() {
        String sql = MomentServiceImpl.buildListQuery("author", "", 7).toCriteria(METADATA).toString();

        assertThat(sql)
                .contains("userId = 'author'")
                .contains("teamId = 7");
    }

    @Test
    void ordersByIdDesc() {
        LambdaQuery<Moment> query = MomentServiceImpl.buildListQuery("", "", 0);
        Sort sort = query.toSort(METADATA);

        assertThat(sort.getOrderFor("id")).isNotNull();
        assertThat(sort.getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void momentUsesLogicalDelete() {
        assertThat(METADATA.logicalDeleteProperty(Moment.class)).contains("isDeleted");
    }
}