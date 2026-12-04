package com.example.orders.exception;

import java.util.UUID;

/**
 * Capa: exception (Java puro).
 *
 * <p>Otra petición cambió la orden entre que esta la leyó y la guardó. No es una regla de negocio
 * rota, por eso no hereda de {@link BusinessException}.</p>
 *
 * <p>La lanza la implementación de {@code OrderRepository} (hoy {@code JpaOrderRepository}, que
 * traduce la excepción de Spring/Hibernate) y el controller la convierte en
 * {@code 409 Conflict}. Al ser propia, ni el service ni el controller dependen de la tecnología
 * de persistencia: cualquier otra implementación solo tiene que lanzar esta clase.</p>
 */
public class ConcurrentOrderModificationException extends RuntimeException {

    private final UUID orderId;

    public ConcurrentOrderModificationException(UUID orderId, Throwable cause) {
        super("La orden " + orderId + " fue modificada por otra petición simultánea", cause);
        this.orderId = orderId;
    }

    public UUID orderId() {
        return orderId;
    }
}
