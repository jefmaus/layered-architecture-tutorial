package com.example.orders.repository.jpa;

import com.example.orders.entity.OrderEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Capa: repository (implementación JPA).
 *
 * <p>Una interfaz y nada más: Spring Data JPA escribe la implementación al arrancar. Hereda
 * {@code save}, {@code findById}, {@code findAll}... y aquí solo se declaran las consultas que
 * faltan. El nombre del método es la consulta:
 * {@code findAllByOrderByCreatedAtAsc} = {@code SELECT * FROM orders ORDER BY created_at ASC}.</p>
 *
 * <p>Trabaja con {@link OrderEntity} (la tabla). Solo la usa {@link JpaOrderRepository}: el
 * service no la ve, porque depende de la interfaz {@code repository.OrderRepository}.</p>
 */
public interface SpringDataOrderRepository extends JpaRepository<OrderEntity, UUID> {

    List<OrderEntity> findAllByOrderByCreatedAtAsc();
}
