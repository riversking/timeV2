package com.rivers.r2dbc.plus.support;

/**
 * 归一化后的分页参数：页码最小 1，页大小默认 20 且不超过 100。
 */
public record PageParams(int page, int size) {

    public static final int DEFAULT_SIZE = 20;

    public static final int MAX_SIZE = 100;

    public static PageParams of(int page, int size) {
        int normalizedPage = Math.max(page, 1);
        int normalizedSize = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        return new PageParams(normalizedPage, normalizedSize);
    }

    public long offset() {
        return (long) (page - 1) * size;
    }
}