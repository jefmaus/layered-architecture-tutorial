package com.example.orders.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Capa: dto. El JSON que llega en {@code POST /api/orders}.
 *
 * <p>Las anotaciones solo comprueban el FORMATO: que cada campo venga. Si falta uno, el
 * controller responde {@code 400} y el service ni se entera.</p>
 *
 * <p>Las reglas de NEGOCIO (al menos una línea, cantidad mayor que cero, precio positivo) no se
 * repiten aquí: las comprueba el model y el error es un {@code 422}. Una regla, un solo sitio.</p>
 */
public record CreateOrderRequest(
        @NotBlank(message = "es obligatorio") String customerId,
        @NotNull(message = "es obligatorio") List<@Valid OrderItemRequest> items) {
}
