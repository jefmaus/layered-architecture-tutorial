package com.example.orders.model;

import com.example.orders.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderItemTest {

    @Test
    @DisplayName("Subtotal = precio × cantidad")
    void subtotal() {
        OrderItem item = new OrderItem("SKU-1", "Teclado", 3, Money.of("10.50"));

        assertThat(item.subtotal()).isEqualTo(Money.of("31.50"));
    }

    @Test
    @DisplayName("La cantidad debe ser mayor que cero")
    void quantityMustBePositive() {
        assertThatThrownBy(() -> new OrderItem("SKU-1", "Teclado", 0, Money.of("10")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("La cantidad debe ser mayor que cero (producto SKU-1)");
    }

    @Test
    @DisplayName("El precio debe ser mayor que cero")
    void priceMustBePositive() {
        assertThatThrownBy(() -> new OrderItem("SKU-1", "Teclado", 1, Money.ZERO))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("precio unitario");
    }

    @Test
    @DisplayName("El producto necesita id y nombre")
    void productNeedsIdAndName() {
        assertThatThrownBy(() -> new OrderItem(" ", "Teclado", 1, Money.of("10")))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> new OrderItem("SKU-1", null, 1, Money.of("10")))
                .isInstanceOf(BusinessException.class);
    }
}
