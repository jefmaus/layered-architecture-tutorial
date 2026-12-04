package com.example.orders.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Capa: model (Java puro).
 *
 * <p>Identificador de una orden. Envolver el {@code UUID} evita confundirlo con el id de un
 * cliente o de un producto: el compilador no deja pasar uno por otro.</p>
 */
public record OrderId(UUID value) {

    public OrderId {
        Objects.requireNonNull(value, "El id de la orden no puede ser nulo");
    }

    /** El id lo decide la aplicación al crear la orden, no la base de datos. */
    public static OrderId newId() {
        return new OrderId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
