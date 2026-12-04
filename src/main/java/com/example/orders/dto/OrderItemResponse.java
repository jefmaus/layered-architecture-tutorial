package com.example.orders.dto;

import java.math.BigDecimal;

/**
 * Capa: dto. Cada línea del JSON de respuesta, con su subtotal ya calculado por el model.
 */
public record OrderItemResponse(
        String productId,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal) {
}
