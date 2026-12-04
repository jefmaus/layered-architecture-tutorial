package com.example.orders.model;

import com.example.orders.exception.BusinessException;

import java.util.Objects;

/**
 * Capa: model (Java puro).
 *
 * <p>Una línea de la orden: producto, cantidad y precio unitario. Solo existe dentro de una
 * {@link Order}. Reglas que comprueba al construirse:</p>
 * <ul>
 *   <li>el producto tiene id y nombre;</li>
 *   <li>la cantidad es mayor que cero;</li>
 *   <li>el precio unitario es mayor que cero.</li>
 * </ul>
 * <p>El DTO de entrada solo comprueba que los campos lleguen. Si la cantidad tiene sentido lo
 * decide esta clase, en un solo sitio.</p>
 */
public record OrderItem(String productId, String productName, int quantity, Money unitPrice) {

    public OrderItem {
        if (productId == null || productId.isBlank()) {
            throw new BusinessException("La línea debe tener un id de producto");
        }
        if (productName == null || productName.isBlank()) {
            throw new BusinessException("La línea debe tener un nombre de producto");
        }
        if (quantity <= 0) {
            throw new BusinessException("La cantidad debe ser mayor que cero (producto " + productId + ")");
        }
        Objects.requireNonNull(unitPrice, "El precio unitario no puede ser nulo");
        if (!unitPrice.isPositive()) {
            throw new BusinessException("El precio unitario debe ser mayor que cero (producto " + productId + ")");
        }
    }

    /** Subtotal = precio unitario × cantidad. */
    public Money subtotal() {
        return unitPrice.multiply(quantity);
    }
}
