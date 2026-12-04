package com.example.orders.repository.jpa;

import com.example.orders.entity.OrderEntity;
import com.example.orders.entity.OrderItemEmbeddable;
import com.example.orders.model.Money;
import com.example.orders.model.Order;
import com.example.orders.model.OrderId;
import com.example.orders.model.OrderItem;
import com.example.orders.model.OrderStatus;

/**
 * Capa: repository (implementación JPA). Convierte entre la fila y el model.
 *
 * <pre>
 *   OrderEntity ──toModel()──▶ Order        (entity → model)
 *   Order       ──toEntity()─▶ OrderEntity  (model  → entity)
 * </pre>
 *
 * <p>Vive junto a {@link JpaOrderRepository} y no es pública: fuera de este paquete nadie sabe
 * que existe {@code OrderEntity}. Las conversiones DTO ⇄ model siguen en {@code mapper.OrderMapper}.</p>
 */
final class OrderEntityMapper {

    private OrderEntityMapper() {
    }

    static Order toModel(OrderEntity entity) {
        return Order.restore(
                new OrderId(entity.getId()),
                entity.getCustomerId(),
                entity.getItems().stream()
                        .map(item -> new OrderItem(
                                item.getProductId(),
                                item.getProductName(),
                                item.getQuantity(),
                                Money.of(item.getUnitPrice())))
                        .toList(),
                OrderStatus.valueOf(entity.getStatus()),
                entity.getCreatedAt(),
                entity.getVersion());   // la versión leída viaja con la orden…
    }

    static OrderEntity toEntity(Order order) {
        return new OrderEntity(
                order.id().value(),
                order.customerId(),
                order.status().name(),
                order.createdAt(),
                order.items().stream()
                        .map(item -> new OrderItemEmbeddable(
                                item.productId(),
                                item.productName(),
                                item.quantity(),
                                item.unitPrice().amount()))
                        .toList(),
                order.version());   // …y vuelve a la fila: Hibernate la usa en el WHERE version = ?
    }
}
