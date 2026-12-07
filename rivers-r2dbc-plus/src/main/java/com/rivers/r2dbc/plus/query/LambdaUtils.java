package com.rivers.r2dbc.plus.query;

import java.beans.Introspector;
import java.lang.invoke.MethodHandleInfo;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 从方法引用中解析实体属性名，解析结果按 lambda 类缓存。
 */
public final class LambdaUtils {

    private static final Map<Class<?>, String> CACHE = new ConcurrentHashMap<>();

    private LambdaUtils() {
    }

    public static <T, R> String propertyName(SFunction<T, R> reference) {
        Objects.requireNonNull(reference, "column reference must not be null");
        String property = CACHE.get(reference.getClass());
        if (property == null) {
            property = resolve(reference);
            CACHE.put(reference.getClass(), property);
        }
        return property;
    }

    private static <T, R> String resolve(SFunction<T, R> reference) {
        SerializedLambda lambda = serializedLambda(reference);
        String method = lambda.getImplMethodName();
        String property;
        if (method.startsWith("get") && method.length() > 3) {
            property = Introspector.decapitalize(method.substring(3));
        } else if (method.startsWith("is") && method.length() > 2 && Character.isUpperCase(method.charAt(2))) {
            property = Introspector.decapitalize(method.substring(2));
        } else {
            throw new IllegalArgumentException("列引用必须使用方法引用，如 Entity::getName，当前方法：" + method);
        }

        int kind = lambda.getImplMethodKind();
        if (kind != MethodHandleInfo.REF_invokeVirtual && kind != MethodHandleInfo.REF_invokeInterface) {
            throw new IllegalArgumentException("列引用必须指向实体的实例方法，如 Entity::getName");
        }
        return property;
    }

    private static <T, R> SerializedLambda serializedLambda(SFunction<T, R> reference) {
        try {
            Method writeReplace = reference.getClass().getDeclaredMethod("writeReplace");
            writeReplace.setAccessible(true);
            Object replacement = writeReplace.invoke(reference);
            if (replacement instanceof SerializedLambda lambda) {
                return lambda;
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("无法解析列引用：" + reference.getClass().getName(), e);
        }
        throw new IllegalArgumentException("列引用必须使用可序列化的方法引用");
    }
}