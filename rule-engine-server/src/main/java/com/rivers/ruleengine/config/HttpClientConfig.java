package com.rivers.ruleengine.config;

import com.rivers.core.http.ProtoHttpClientFactory;
import com.rivers.proto.UserDetailRes;
import com.rivers.ruleengine.client.UserServiceClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 声明式 HTTP 客户端注册（{@code @HttpExchange} 接口代理，proto 类型收发）。
 * 公共工厂 ProtoHttpClientFactory（rivers-core 自动装配）负责 proto-aware 编解码器、
 * 网关共享密钥与超时；这里只声明客户端的 proto 响应类型。
 */
@Configuration
public class HttpClientConfig {

    @Bean
    public UserServiceClient userServiceClient(ProtoHttpClientFactory factory) {
        return factory.create(UserServiceClient.class, UserDetailRes.class);
    }
}