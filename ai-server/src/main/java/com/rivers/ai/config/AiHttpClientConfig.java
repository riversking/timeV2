package com.rivers.ai.config;

import com.rivers.ai.client.MomentServerClient;
import com.rivers.ai.client.NbaServerClient;
import io.netty.channel.ChannelOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.support.WebClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
public class AiHttpClientConfig {

    /** 内部服务直连需携带网关共享密钥（nba-server 有 GatewaySecretFilter） */
    @Value("${rivers.gateway.secret:${RIVERS_GATEWAY_SECRET:}}")
    private String gatewaySecret;

    @Bean
    public NbaServerClient nbaServerClient(WebClient.Builder webClientBuilder) {
        return createClient(webClientBuilder, NbaServerClient.class);
    }

    @Bean
    public MomentServerClient momentServerClient(WebClient.Builder webClientBuilder) {
        return createClient(webClientBuilder, MomentServerClient.class);
    }

    private <T> T createClient(WebClient.Builder webClientBuilder, Class<T> clientType) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 3000)
                .responseTimeout(Duration.ofSeconds(8));
        WebClient webClient = webClientBuilder.clone()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .defaultHeader("X-Gateway-Secret", gatewaySecret)
                .build();
        return HttpServiceProxyFactory
                .builderFor(WebClientAdapter.create(webClient))
                .build()
                .createClient(clientType);
    }
}