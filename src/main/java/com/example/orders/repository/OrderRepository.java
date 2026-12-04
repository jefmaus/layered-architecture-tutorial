package com.example.orders.repository;

import com.example.orders.model.Order;
import com.example.orders.model.OrderId;

import java.util.List;
import java.util.Optional;

/**
 * Capa: repository. <b>El contrato</b>: qué necesita el service de la base de datos.
 *
 * <p>Es una interfaz de Java puro que habla en términos del model ({@link Order}, {@link OrderId}).
 * No extiende {@code JpaRepository}, no conoce {@code OrderEntity} y no importa nada de Spring
 * ni de JPA. El service solo ve esto.</p>
 *
 * <p>La implementación vive aparte, en {@code repository.jpa}: {@code JpaOrderRepository} la
 * cumple con Spring Data JPA y H2. Para cambiar de base de datos (Mongo, JDBC a mano, otra API...)
 * se escribe otra implementación de esta interfaz en su propio paquete y se borra la de JPA. El
 * service, el model, el controller y sus tests no cambian.</p>
 *
 * <pre>
 *   OrderService ──usa──▶ OrderRepository (esta interfaz)
 *                                ▲
 *                                │ implementa
 *                         JpaOrderRepository ──usa──▶ SpringDataOrderRepository ──▶ OrderEntity ──▶ H2
 * </pre>
 */
public interface OrderRepository {

    /** La orden con ese id, o vacío si no existe. */
    Optional<Order> findById(OrderId id);

    /** Todas las órdenes, de la más antigua a la más nueva. */
    List<Order> findAllOldestFirst();

    /**
     * Guarda la orden: la crea si es nueva y la actualiza si ya existía.
     *
     * @throws com.example.orders.exception.ConcurrentOrderModificationException si otra petición la
     *         cambió desde que se leyó (cualquier implementación debe detectarlo y avisar con esta
     *         excepción, traduciendo la de su tecnología si hace falta)
     */
    void save(Order order);
}
