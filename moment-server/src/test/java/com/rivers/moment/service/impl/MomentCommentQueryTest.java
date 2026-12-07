package com.rivers.moment.service.impl;

import com.rivers.moment.entity.MomentComment;
import com.rivers.r2dbc.plus.support.EntityMetadata;
import com.rivers.r2dbc.plus.support.MappingContextEntityMetadata;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.mapping.R2dbcMappingContext;

import static org.assertj.core.api.Assertions.assertThat;

class MomentCommentQueryTest {

    private static final EntityMetadata METADATA =
            new MappingContextEntityMetadata(new R2dbcMappingContext());

    @Test
    void filtersTopLevelCommentsAndSortsDesc() {
        String sql = MomentServiceImpl.buildTopLevelCommentQuery(13).toCriteria(METADATA).toString();

        assertThat(sql)
                .contains("momentId = 13")
                .contains("parentId = 0");

        Sort sort = MomentServiceImpl.buildTopLevelCommentQuery(13).toSort(METADATA);
        assertThat(sort.getOrderFor("id")).isNotNull();
        assertThat(sort.getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void commentUsesLogicalDelete() {
        assertThat(METADATA.logicalDeleteProperty(MomentComment.class)).contains("isDeleted");
    }
}