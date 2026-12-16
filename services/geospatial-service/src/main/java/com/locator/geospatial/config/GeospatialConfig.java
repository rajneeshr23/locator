package com.locator.geospatial.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GeospatialConfig {

    @Bean
    public OpenAPI geospatialOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Locator Geospatial Service API")
                        .version("1.0.0")
                        .description("PostGIS buildings, entrances, handover points, landmarks, access paths, and geofencing."))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
