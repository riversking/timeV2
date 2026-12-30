package com.rivers.approval.config;

import com.rivers.approval.client.RuleEngineClient;
import com.rivers.approval.client.UserServiceClient;
import com.rivers.core.http.ProtoHttpClientFactory;
import com.rivers.proto.ResolveAssigneesRes;
import com.rivers.proto.RoleUserPageRes;
import com.rivers.proto.RouteGatewayRes;
import com.rivers.proto.UserDetailRes;
import com.rivers.proto.ValidateDefinitionRes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 声明式 HTTP 客户端注册（{@code @HttpExchange} 接口代理，proto 类型收发）。
 * <p>
 * 公共工厂 {@link ProtoHttpClientFactory}（rivers-core 自动装配）负责 proto-aware 编解码器、
 * 网关共享密钥与超时；这里只声明各客户端的 proto 响应类型。
 */
@Configuration
public class HttpClientConfig {

    @Bean
    public UserServiceClient userServiceClient(ProtoHttpClientFactory factory) {
        return factory.create(UserServiceClient.class,
                UserDetailRes.class, RoleUserPageRes.class);
    }

    /** rule-engine-server 声明式客户端（approval.rule-engine.mode=remote 时使用） */
    @Bean
    public RuleEngineClient ruleEngineClient(ProtoHttpClientFactory factory) {
        return factory.create(RuleEngineClient.class,
                ResolveAssigneesRes.class, RouteGatewayRes.class, ValidateDefinitionRes.class);
    }
}