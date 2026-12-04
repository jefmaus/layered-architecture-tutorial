package com.example.orders.mapper;

import com.example.orders.dto.OrderItemRequest;
import com.example.orders.dto.OrderResponse;
import com.example.orders.exception.BusinessException;
import com.example.orders.model.Money;
import com.example.orders.model.Order;
import com.example.orders.model.OrderItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El mapper DTO ⇄ model solo copia. La conversión fila ⇄ model se prueba en
 * {@code repository.jpa.OrderEntityMapperTest}.
 */
class OrderMapperTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private static Order confirmedOrder() {
        Order order = Order.create("customer-1", List.of(
                new OrderItem("SKU-1", "Teclado", 2, Money.of("10.00")),
                new OrderItem("SKU-2", "Monitor", 1, Money.of("150.50"))), NOW);
        order.confirm();
        return order;
    }

    @Test
    @DisplayName("La respuesta lleva el subtotal de cada línea y el total que calculó el model")
    void responseCarriesTotals() {
        Order order = confirmedOrder();

        OrderResponse response = OrderMapper.toResponse(order);

        assertThat(response.id()).isEqualTo(order.id().toString());
        assertThat(response.status()).isEqualTo("CONFIRMED");
        assertThat(response.items().getFirst().subtotal()).isEqualByComparingTo("20.00");
        assertThat(response.total()).isEqualByComparingTo("170.50");
    }

    @Test
    @DisplayName("Al pasar de DTO a model, la regla de la cantidad la aplica OrderItem")
    void requestLinesGoThroughModelRules() {
        List<OrderItem> items = OrderMapper.toItems(List.of(
                new OrderItemRequest("SKU-1", "Teclado", 2, new BigDecimal("10"))));
        assertThat(items.getFirst().subtotal()).isEqualTo(Money.of("20"));

        assertThatThrownBy(() -> OrderMapper.toItems(List.of(
                new OrderItemRequest("SKU-1", "Teclado", 0, new BigDecimal("10")))))
                .isInstanceOf(BusinessException.class);
    }
}
