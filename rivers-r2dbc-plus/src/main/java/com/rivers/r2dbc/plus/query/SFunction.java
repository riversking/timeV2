package com.rivers.r2dbc.plus.query;

import java.io.Serializable;
import java.util.function.Function;

/**
 * 可序列化的属性引用，仅支持方法引用（如 {@code User::getName}）。
 */
@FunctionalInterface
public interface SFunction<T, R> extends Function<T, R>, Serializable {
}