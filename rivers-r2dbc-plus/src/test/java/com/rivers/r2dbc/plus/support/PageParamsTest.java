package com.rivers.r2dbc.plus.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PageParamsTest {

    @Test
    void clampsInvalidPageAndSize() {
        PageParams params = PageParams.of(0, 0);

        assertThat(params.page()).isEqualTo(1);
        assertThat(params.size()).isEqualTo(PageParams.DEFAULT_SIZE);
        assertThat(params.offset()).isZero();
    }

    @Test
    void capsOversizedPageSize() {
        assertThat(PageParams.of(1, 500).size()).isEqualTo(PageParams.MAX_SIZE);
    }

    @Test
    void computesLongOffset() {
        assertThat(PageParams.of(3, 20).offset()).isEqualTo(40L);
        assertThat(PageParams.of(Integer.MAX_VALUE, 100).offset()).isEqualTo(214_748_364_600L);
    }
}