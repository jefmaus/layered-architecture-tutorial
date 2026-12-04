package com.example.orders.repository.jpa;

import com.example.orders.exception.ConcurrentOrderModificationException;
import com.example.orders.model.Order;
import com.example.orders.model.OrderId;
import com.example.orders.repository.OrderRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Capa: repository (implementación JPA de {@link OrderRepository}).
 *
 * <p>Traduce el contrato, que habla de {@link Order}, a Spring Data JPA, que habla de
 * {@code OrderEntity}: convierte con {@link OrderEntityMapper} y delega en
 * {@link SpringDataOrderRepository}. No tiene reglas de negocio ni abre transacciones: la
 * transacción la abre el service y esta clase trabaja dentro de ella.</p>
 *
 * <p>Todo lo que es JPA queda en este paquete (y en {@code entity}). Para cambiar de base de
 * datos se reemplaza este paquete por otro que implemente {@link OrderRepository}.</p>
 */
@Repository
public class JpaOrderRepository implements OrderRepository {

    private final SpringDataOrderRepository jpa;

    public JpaOrderRepository(SpringDataOrderRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Order> findById(OrderId id) {
        return jpa.findById(id.value()).map(OrderEntityMapper::toModel);
    }

    @Override
    public List<Order> findAllOldestFirst() {
        return jpa.findAllByOrderByCreatedAtAsc().stream()
                .map(OrderEntityMapper::toModel)
                .toList();
    }

    @Override
    public void save(Order order) {
        try {
            // saveAndFlush: JPA solo encola el cambio; el UPDATE ... WHERE version = ? se ejecuta en el
            // flush. Sin él, el choque saltaría al hacer commit, fuera de este try/catch.
            jpa.saveAndFlush(OrderEntityMapper.toEntity(order));
        } catch (OptimisticLockingFailureException ex) {
            // La excepción de Spring no sale de este paquete: arriba solo se conoce la propia.
            throw new ConcurrentOrderModificationException(order.id().value(), ex);
        }
    }
}
