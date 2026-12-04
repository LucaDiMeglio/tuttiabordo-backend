package com.example.tuttiabordo.backend.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configurazione Swagger / OpenAPI con schema di sicurezza Bearer JWT per testare
 * direttamente da browser gli endpoint autista.
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI tuttiABordoOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TuttiABordo API — Trasporto Universitario UNISA")
                        .version("1.0.0")
                        .description("API REST e Server-Sent Events (SSE) per monitoraggio corse, GPS live, ritardi e affollamento."))
                .components(new Components().addSecuritySchemes(
                        BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
