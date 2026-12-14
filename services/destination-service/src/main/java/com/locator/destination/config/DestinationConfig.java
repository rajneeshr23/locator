package com.locator.destination.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DestinationConfig {

    @Bean
    public OpenAPI destinationOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Locator Destination Service API")
                        .version("1.0.0")
                        .description("Customer delivery destinations, building/flat context, and preferred entrance/handover references."))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
