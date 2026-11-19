package com.rivers.batch.config;

import com.rivers.core.client.DynamicServiceClient;
import io.netty.channel.ChannelOption;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

/**
 * 任务分发 HTTP 客户端超时配置：
 * 连接 5 秒、响应 30 秒，避免下游无响应时 Quartz 工作线程被永久占用。
 */
@Configuration(proxyBeanMethods = false)
public class HttpClientTimeoutConfig {

    private static final int CONNECT_TIMEOUT_MILLIS = 5_000;

    private static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(30);

    @Bean
    @Primary
    DynamicServiceClient dynamicServiceClient(@LoadBalanced WebClient.Builder builder,
                                              DiscoveryClient discoveryClient,
                                              @Value("${rivers.gateway.secret:${RIVERS_GATEWAY_SECRET:}}")
                                              String gatewaySecret) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, CONNECT_TIMEOUT_MILLIS)
                .responseTimeout(RESPONSE_TIMEOUT);
        WebClient.Builder clientBuilder = builder.clone()
                .clientConnector(new ReactorClientHttpConnector(httpClient));
        if (StringUtils.isNotBlank(gatewaySecret)) {
            clientBuilder.defaultHeader("X-Gateway-Secret", gatewaySecret);
        }
        return new DynamicServiceClient(clientBuilder, discoveryClient);
    }
}