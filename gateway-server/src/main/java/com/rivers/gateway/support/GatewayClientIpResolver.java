package com.rivers.gateway.support;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;

import java.util.Arrays;

/**
 * 真实客户端 IP 解析：仅信任可信代理（精确 IP / CIDR）转发的 X-Forwarded-For。
 */
@Component
public class GatewayClientIpResolver {

    @Value("${gateway.trusted-proxies:127.0.0.1,::1,0:0:0:0:0:0:0:1}")
    private String trustedProxies;

    public String resolve(ServerWebExchange exchange) {
        var remote = exchange.getRequest().getRemoteAddress();
        String remoteIp = remote != null && remote.getAddress() != null
                ? remote.getAddress().getHostAddress() : "";
        if (!isTrustedProxy(remoteIp)) {
            return remoteIp;
        }
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (!StringUtils.hasText(forwarded)) {
            return remoteIp;
        }
        String first = forwarded.split(",", 2)[0].trim();
        return StringUtils.hasText(first) ? first : remoteIp;
    }

    private boolean isTrustedProxy(String ip) {
        return Arrays.stream(trustedProxies.split(","))
                .map(String::trim)
                .filter(pattern -> !pattern.isEmpty())
                .anyMatch(pattern -> matchesProxyPattern(pattern, ip));
    }

    private static boolean matchesProxyPattern(String pattern, String ip) {
        if (pattern.equals(ip)) {
            return true;
        }
        int slash = pattern.indexOf('/');
        if (slash <= 0) {
            return false;
        }
        long network = parseIpv4(pattern.substring(0, slash));
        long address = parseIpv4(ip);
        int prefix = parseDigits(pattern.substring(slash + 1));
        if (network < 0 || address < 0 || prefix < 0 || prefix > 32) {
            return false;
        }
        long mask = prefix == 0 ? 0 : (0xFFFFFFFFL << (32 - prefix)) & 0xFFFFFFFFL;
        return (network & mask) == (address & mask);
    }

    private static long parseIpv4(String value) {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) {
            return -1;
        }
        long result = 0;
        for (String part : parts) {
            int octet = parseDigits(part);
            if (octet < 0 || octet > 255) {
                return -1;
            }
            result = (result << 8) | octet;
        }
        return result;
    }

    private static int parseDigits(String value) {
        if (value.isEmpty() || value.length() > 3) {
            return -1;
        }
        int result = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
            result = result * 10 + (c - '0');
        }
        return result;
    }
}
