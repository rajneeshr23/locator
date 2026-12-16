package com.locator.handover.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class HandoverConfig {

    @Bean
    public OpenAPI handoverOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Locator Handover Recommendation Service API")
                .version("1.0.0")
                .description("Transparent rule-based handover point scoring, restriction filtering, preference overrides, and selection confirmation."));
    }

    @Bean
    public RestClient handoverRestClient(HandoverProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = (int) Math.max(1000L, properties.requestTimeoutMs());
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        return RestClient.builder().requestFactory(factory).build();
    }
}
