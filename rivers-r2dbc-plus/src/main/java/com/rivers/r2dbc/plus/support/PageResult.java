package com.rivers.r2dbc.plus.support;

import java.util.List;

/**
 * 分页结果。页码从 1 开始，size 为实际生效的页大小。
 */
public record PageResult<T>(List<T> records, long total, int page, int size) {

    public PageResult {
        records = List.copyOf(records);
    }

    public static <T> PageResult<T> empty(int page, int size) {
        return new PageResult<>(List.of(), 0, page, size);
    }
}