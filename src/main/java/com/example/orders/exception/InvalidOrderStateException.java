package com.example.orders.exception;

import java.util.UUID;

/**
 * Capa: exception (Java puro).
 *
 * <p>Cambio de estado no permitido, por ejemplo confirmar una orden cancelada. La lanza
 * {@code Order} y el controller la convierte en {@code 409 Conflict}.</p>
 *
 * <p>Guarda los estados como texto, no como {@code OrderStatus}. Así el paquete exception no
 * depende del paquete model, y el controller puede leer la excepción sin conocer el model.</p>
 */
public class InvalidOrderStateException extends BusinessException {

    private final UUID orderId;
    private final String currentStatus;
    private final String targetStatus;

    public InvalidOrderStateException(UUID orderId, String currentStatus, String targetStatus) {
        super("La orden %s no puede pasar de %s a %s".formatted(orderId, currentStatus, targetStatus));
        this.orderId = orderId;
        this.currentStatus = currentStatus;
        this.targetStatus = targetStatus;
    }

    public UUID orderId() {
        return orderId;
    }

    public String currentStatus() {
        return currentStatus;
    }

    public String targetStatus() {
        return targetStatus;
    }
}
