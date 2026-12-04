package com.example.orders.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * Capa: dto. Cada línea del JSON de entrada.
 *
 * <p>{@code Integer} y no {@code int}: con {@code int}, un campo que falta llegaría como {@code 0}
 * y no se podría distinguir de un cero escrito a propósito.</p>
 */
public record OrderItemRequest(
        @NotBlank(message = "es obligatorio") String productId,
        @NotBlank(message = "es obligatorio") String productName,
        @NotNull(message = "es obligatorio") Integer quantity,
        @NotNull(message = "es obligatorio") BigDecimal unitPrice) {
}
