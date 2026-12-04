package com.example.orders.mapper;

import com.example.orders.dto.OrderItemRequest;
import com.example.orders.dto.OrderItemResponse;
import com.example.orders.dto.OrderResponse;
import com.example.orders.model.Money;
import com.example.orders.model.Order;
import com.example.orders.model.OrderItem;

import java.util.List;

/**
 * Capa: mapper. Traduce entre los DTO del API y el model.
 *
 * <pre>
 *   CreateOrderRequest ──toItems()────▶ List&lt;OrderItem&gt;   (dto   → model)
 *   Order              ──toResponse()─▶ OrderResponse     (model → dto)
 * </pre>
 *
 * <p>No conoce la entity: la conversión fila ⇄ model es asunto de la base de datos y vive con
 * ella, en {@code repository.jpa.OrderEntityMapper}. Así, cambiar de base de datos no toca este
 * mapper.</p>
 *
 * <p>Solo copia datos: no decide nada. Construir un {@link OrderItem} sí puede lanzar una
 * {@code BusinessException}, pero esa regla la comprueba el model, no el mapper.</p>
 *
 * <p>Se escribe a mano para que se vea qué hace. En un proyecto grande lo genera MapStruct.</p>
 */
public final class OrderMapper {

    private OrderMapper() {
    }

    public static List<OrderItem> toItems(List<OrderItemRequest> items) {
        return items.stream()
                .map(item -> new OrderItem(
                        item.productId(),
                        item.productName(),
                        item.quantity(),
                        Money.of(item.unitPrice())))
                .toList();
    }

    public static OrderResponse toResponse(Order order) {
        return new OrderResponse(
                order.id().toString(),
                order.customerId(),
                order.status().name(),
                order.items().stream()
                        .map(item -> new OrderItemResponse(
                                item.productId(),
                                item.productName(),
                                item.quantity(),
                                item.unitPrice().amount(),
                                item.subtotal().amount()))
                        .toList(),
                order.total().amount(),
                order.createdAt());
    }
}
