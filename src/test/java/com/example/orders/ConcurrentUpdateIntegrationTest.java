package com.example.orders;

import com.example.orders.dto.CreateOrderRequest;
import com.example.orders.dto.OrderItemRequest;
import com.example.orders.exception.ConcurrentOrderModificationException;
import com.example.orders.model.Order;
import com.example.orders.model.OrderId;
import com.example.orders.repository.OrderRepository;
import com.example.orders.service.NotificationService;
import com.example.orders.service.OrderService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

/**
 * Dos peticiones cambian la misma orden a la vez: el problema que resuelve {@code @Version}.
 *
 * <pre>
 *   Petición B: lee la orden (PENDING, versión 0) y decide cancelarla
 *   Petición A: confirma la misma orden y hace commit         → la fila pasa a versión 1
 *   Petición B: guarda con la versión 0 que leyó              → UPDATE ... WHERE version = 0
 *                                                               no encuentra la fila → choque
 * </pre>
 *
 * <p>Sin {@code @Version}, B guardaría CANCELLED encima de la confirmación de A sin que nadie se
 * enterara. Con {@code @Version}, B falla, su transacción hace rollback y la API responde 409.</p>
 */
@SpringBootTest(properties = "app.demo-data.enabled=false")
class ConcurrentUpdateIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private NotificationService notificationService;

    @Test
    @DisplayName("Dos peticiones a la vez: la segunda en guardar choca y no pisa a la primera")
    void secondWriterLoses() {
        UUID id = UUID.fromString(orderService.createOrder(new CreateOrderRequest("customer-1", List.of(
                new OrderItemRequest("SKU-1", "Teclado", 1, new BigDecimal("10"))))).id());

        // La petición B hace los mismos pasos que OrderService.cancelOrder, pero aquí podemos
        // meter a la petición A justo entre "leer" y "guardar".
        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Order b = orderRepository.findById(new OrderId(id)).orElseThrow();          // B lee: PENDING, v0
            b.cancel();                                                                   // B decide cancelar

            CompletableFuture.runAsync(() -> orderService.confirmOrder(id)).join();      // A confirma y hace commit: v1

            orderRepository.save(b);                                                      // B guarda con v0
        })).isInstanceOf(ConcurrentOrderModificationException.class);

        // La confirmación de A sobrevive: B no la pisó.
        assertThat(orderService.getOrder(id).status()).isEqualTo("CONFIRMED");
        verify(notificationService).notifyOrderConfirmed(any());
    }
}
