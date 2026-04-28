package com.cpcoach.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the {@code bearerAuth} security scheme so Swagger UI shows an
 * "Authorize" button. Endpoints opt in via @SecurityRequirement(name = "bearerAuth").
 *
 * Click Authorize, paste the JWT (without the "Bearer " prefix),
 * and Swagger sends the Authorization header on every protected call.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI cpCoachOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("CP Coach API")
                        .description("Progressive hints and submission analysis for Codeforces")
                        .version("v1"))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Paste the JWT returned from /api/v1/auth/login " +
                                             "or /api/v1/auth/register. Swagger adds the " +
                                             "'Bearer ' prefix automatically.")));
    }
}
