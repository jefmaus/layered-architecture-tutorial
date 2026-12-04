package com.example.orders;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Arranque de Spring Boot.
 *
 * <p>Vive en el paquete raíz para que el escaneo de componentes encuentre todas las capas que
 * cuelgan de él. El proyecto está organizado <b>por capas</b>: un paquete por tipo de clase.</p>
 *
 * <pre>
 *  com.example.orders
 *   ├── controller   → recibe HTTP y devuelve JSON                         (@RestController)
 *   ├── dto          → la forma del JSON que entra y sale                  (records)
 *   ├── service      → interfaces de los servicios
 *   │    └── impl    → la implementación: orquesta y abre la transacción   (@Service, @Transactional)
 *   ├── model        → clases puras con las reglas de negocio              (Java puro)
 *   ├── exception    → excepciones de negocio                              (Java puro)
 *   ├── mapper       → traduce dto ⇄ model ⇄ entity
 *   ├── repository   → acceso a datos                                      (Spring Data JPA)
 *   ├── entity       → las tablas                                          (@Entity)
 *   └── config       → configuración y datos de ejemplo
 * </pre>
 */
@SpringBootApplication
public class LayeredArchitectureTutorialApplication {

    public static void main(String[] args) {
        SpringApplication.run(LayeredArchitectureTutorialApplication.class, args);
    }
}
