package com.example.orders.exception;

import java.util.UUID;

/**
 * Capa: exception (Java puro).
 *
 * <p>La orden pedida no existe. No es una regla de negocio rota, por eso no hereda de
 * {@link BusinessException}: la lanza el service cuando el repository no encuentra la fila,
 * y el controller la convierte en {@code 404 Not Found}.</p>
 */
public class OrderNotFoundException extends RuntimeException {

    private final UUID orderId;

    public OrderNotFoundException(UUID orderId) {
        super("No existe la orden " + orderId);
        this.orderId = orderId;
    }

    public UUID orderId() {
        return orderId;
    }
}
