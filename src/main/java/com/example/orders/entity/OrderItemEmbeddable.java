package com.example.orders.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

/**
 * Capa: entity. Es una fila de la tabla {@code order_items}.
 *
 * <p>{@code @Embeddable} y no {@code @Entity} porque una línea no tiene id propio: solo existe
 * dentro de su orden. Su gemelo puro es {@code model.OrderItem}.</p>
 */
@Embeddable
public class OrderItemEmbeddable {

    @Column(name = "product_id", nullable = false)
    private String productId;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal unitPrice;

    /** Lo usa JPA al leer una fila. */
    protected OrderItemEmbeddable() {
    }

    public OrderItemEmbeddable(String productId, String productName, int quantity, BigDecimal unitPrice) {
        this.productId = productId;
        this.productName = productName;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public String getProductId() {
        return productId;
    }

    public String getProductName() {
        return productName;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }
}
