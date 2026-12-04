package com.example.orders.config;

import com.example.orders.dto.CreateOrderRequest;
import com.example.orders.dto.OrderItemRequest;
import com.example.orders.dto.OrderResponse;
import com.example.orders.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Capa: config.
 *
 * <p>Crea dos órdenes de ejemplo al arrancar, una confirmada y otra pendiente. Usa el mismo
 * {@link OrderService} que el controller: no inserta filas a mano, así que los datos de ejemplo
 * también pasan por las reglas del model.</p>
 *
 * <p>Se desactiva con {@code app.demo-data.enabled=false} (los tests lo hacen).</p>
 */
@Component
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")
public class DemoDataLoader implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);

    private final OrderService orderService;

    public DemoDataLoader(OrderService orderService) {
        this.orderService = orderService;
    }

    @Override
    public void run(String... args) {
        OrderResponse laptop = orderService.createOrder(new CreateOrderRequest("customer-ana", List.of(
                new OrderItemRequest("SKU-LAPTOP", "Portátil 14\"", 1, new BigDecimal("1299.90")),
                new OrderItemRequest("SKU-MOUSE", "Ratón inalámbrico", 2, new BigDecimal("24.50")))));
        orderService.confirmOrder(UUID.fromString(laptop.id()));

        OrderResponse book = orderService.createOrder(new CreateOrderRequest("customer-luis", List.of(
                new OrderItemRequest("SKU-BOOK", "Libro: Patterns of Enterprise Application Architecture", 1, new BigDecimal("54.99")))));

        log.info("[DEMO] Órdenes de ejemplo creadas: {} (CONFIRMED) y {} (PENDING)", laptop.id(), book.id());
    }
}
