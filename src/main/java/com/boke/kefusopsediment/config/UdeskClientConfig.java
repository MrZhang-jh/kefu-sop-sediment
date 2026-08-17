package com.boke.kefusopsediment.config;

import com.boke.kefusopsediment.integration.udesk.RequestRateLimiter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties({UdeskClientProperties.class, FeishuProperties.class})
public class UdeskClientConfig {
    @Bean
    RestClient udeskRestClient(UdeskClientProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory);
        if (properties.authorization() != null && !properties.authorization().isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, properties.authorization());
        }
        return builder.build();
    }

    @Bean("udeskTicketRateLimiter")
    RequestRateLimiter ticketRateLimiter(UdeskClientProperties properties) {
        return new RequestRateLimiter(properties.tickets().qps(), properties.tickets().maxConcurrent(),
                properties.tickets().maxWait());
    }

    @Bean("udeskSessionRateLimiter")
    RequestRateLimiter sessionRateLimiter(UdeskClientProperties properties) {
        return new RequestRateLimiter(properties.sessions().qps(), properties.sessions().maxConcurrent(),
                properties.sessions().maxWait());
    }
}
