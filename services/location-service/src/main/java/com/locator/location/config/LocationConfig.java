package com.locator.location.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LocationConfig {

    @Bean
    public OpenAPI locationOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Locator Location Service API")
                .version("1.0.0")
                .description("Partner location ingestion, 2D Kalman smoothing, corridor snapping, bounded dead reckoning, and Redis live tracking."));
    }
}
