package com.example.orders;

import com.example.orders.dto.CreateOrderRequest;
import com.example.orders.dto.OrderItemRequest;
import com.example.orders.dto.OrderResponse;
import com.example.orders.service.NotificationService;
import com.example.orders.service.OrderService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;

/**
 * El aviso al cliente sale DESPUÉS del commit.
 *
 * <p>{@code OrderService} guarda dentro de {@code transaction.execute(...)} y avisa cuando ese
 * bloque ya terminó. Este test lo comprueba con Spring y la base de datos de verdad; el aviso es
 * un mock para poder vigilarlo y hacerlo fallar.</p>
 */
@SpringBootTest(properties = "app.demo-data.enabled=false")
class NotificationAfterCommitIntegrationTest {

    @MockitoBean
    private NotificationService notificationService;

    @Autowired
    private OrderService orderService;

    private UUID newPendingOrder() {
        return UUID.fromString(orderService.createOrder(new CreateOrderRequest("customer-1", List.of(
                new OrderItemRequest("SKU-1", "Teclado", 1, new BigDecimal("10"))))).id());
    }

    @Test
    @DisplayName("Cuando se avisa, la transacción ya terminó: la orden ya está guardada")
    void notifiesOutsideTheTransaction() {
        UUID id = newPendingOrder();
        AtomicBoolean insideTransaction = new AtomicBoolean(true);
        willAnswer(call -> {
            insideTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            return null;
        }).given(notificationService).notifyOrderConfirmed(any());

        orderService.confirmOrder(id);

        assertThat(insideTransaction).as("¿se avisó dentro de la transacción?").isFalse();
        assertThat(orderService.getOrder(id).status()).isEqualTo("CONFIRMED");
    }

    @Test
    @DisplayName("Si el aviso falla, la orden queda CONFIRMED y la operación responde bien")
    void failedNotificationKeepsTheOrder() {
        UUID id = newPendingOrder();
        willThrow(new IllegalStateException("Servidor de correo caído"))
                .given(notificationService).notifyOrderConfirmed(any());

        OrderResponse response = orderService.confirmOrder(id);

        assertThat(response.status()).isEqualTo("CONFIRMED");
        assertThat(orderService.getOrder(id).status()).isEqualTo("CONFIRMED");
    }
}
