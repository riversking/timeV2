package com.rivers.gateway.support;

import com.rivers.core.constant.SessionConstant;
import org.springframework.http.ResponseCookie;
import org.springframework.web.server.ServerWebExchange;

/**
 * 网关会话 Cookie 写入/清除（HttpOnly + SameSite=Lax）。
 */
public final class GatewaySessionCookie {

    public static final String SESSION_COOKIE = "NBA_SESSION";

    private GatewaySessionCookie() {
    }

    public static void write(ServerWebExchange exchange, String sessionId) {
        exchange.getResponse().addCookie(ResponseCookie.from(SESSION_COOKIE, sessionId)
                .httpOnly(true)
                .secure(isSecure(exchange))
                .sameSite("Lax")
                .path("/")
                .maxAge(SessionConstant.SESSION_TTL)
                .build());
    }

    public static void clear(ServerWebExchange exchange) {
        exchange.getResponse().addCookie(ResponseCookie.from(SESSION_COOKIE, "")
                .httpOnly(true)
                .secure(isSecure(exchange))
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build());
    }

    private static boolean isSecure(ServerWebExchange exchange) {
        String forwardedProto = exchange.getRequest().getHeaders().getFirst("X-Forwarded-Proto");
        return "https".equalsIgnoreCase(forwardedProto)
                || "https".equalsIgnoreCase(exchange.getRequest().getURI().getScheme());
    }
}
