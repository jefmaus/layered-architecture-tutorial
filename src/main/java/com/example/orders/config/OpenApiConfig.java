package com.example.orders.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Capa: config.
 *
 * <p>Título y descripción de la documentación OpenAPI. Swagger UI: http://localhost:8080/swagger-ui.html</p>
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI ordersOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Gestión de Órdenes · Arquitectura en capas")
                .version("1.0")
                .description("Controller → Service → Repository → Entity, con un model puro que guarda las reglas de negocio."));
    }
}
