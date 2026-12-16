package com.locator.navigation.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class NavigationConfig {

    @Bean
    public OpenAPI navigationOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Locator Navigation Service API")
                .version("1.0.0")
                .description("Provider-independent turn-by-turn routing, entrance/handover targeting, last-50m access guidance, and recalculation."));
    }

    @Bean
    public RestClient navigationRestClient(NavigationProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = (int) Math.max(1000L, properties.requestTimeoutMs());
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        return RestClient.builder().requestFactory(factory).build();
    }
}
