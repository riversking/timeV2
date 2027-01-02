package com.rivers.gateway.constant;

import java.time.Duration;
import java.util.List;

public final class GatewayConstants {

    public static final String ATTR_LOGIN_USER = "gateway.loginUser";
    public static final String LOGIN_USER = "loginUser";
    public static final int MAX_BODY_BUFFER_SIZE = 1024 * 1024;
    public static final Duration BODY_READ_TIMEOUT = Duration.ofSeconds(30);
    public static final List<String> DEFAULT_IGNORE_URLS = List.of("/user-server/ws/**");

    private GatewayConstants() {
    }
}
