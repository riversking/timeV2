package com.rivers.gateway.support;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import static com.rivers.gateway.constant.GatewayConstants.MAX_BODY_BUFFER_SIZE;

@Slf4j
public final class GatewayFilterSupport {

    private GatewayFilterSupport() {
    }

    public static boolean isJsonContentType(@Nullable MediaType contentType) {
        return contentType != null
                && (contentType.isCompatibleWith(MediaType.APPLICATION_JSON)
                || contentType.getSubtype().endsWith("+json"));
    }

    /**
     * 身份头值需保证 ISO-8859-1 安全传输，用户名（可能为中文）统一 URL 编码，
     * 下游服务按同一约定解码
     */
    public static String encodeIdentityHeader(@Nullable String value) {
        return URLEncoder.encode(StringUtils.hasText(value) ? value : "", StandardCharsets.UTF_8);
    }

    public static void logFamilyRevoked(String reason, String key, String value) {
        log.warn("{}，整族吊销: {}={}", reason, key, value);
    }

    public static void logOversizedBody(HttpHeaders headers, String path) {
        log.warn("Body size {} exceeds limit {} for {}",
                headers.getContentLength(), MAX_BODY_BUFFER_SIZE, path);
    }

    public static void logStatusCheckFailed(String action, String userId, Throwable e) {
        log.error("{}失败，按失效处理: userId={}", action, userId, e);
    }
}
