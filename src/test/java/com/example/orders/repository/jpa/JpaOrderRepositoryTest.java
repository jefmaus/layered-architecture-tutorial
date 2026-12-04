package com.example.orders.repository.jpa;

import com.example.orders.exception.ConcurrentOrderModificationException;
import com.example.orders.model.Money;
import com.example.orders.model.Order;
import com.example.orders.model.OrderItem;
import com.example.orders.model.OrderStatus;
import com.example.orders.repository.OrderRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La implementación JPA cumple el contrato {@link OrderRepository} contra H2: guarda un
 * {@link Order} y lo devuelve igual. Si mañana se escribe otra implementación (Mongo, JDBC...),
 * necesita un test como este.
 */
@DataJpaTest
@Import(JpaOrderRepository.class)
class JpaOrderRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private OrderRepository repository;

    @Autowired
    private EntityManager entityManager;

    private static Order newOrder(Instant createdAt) {
        return Order.create("customer-1", List.of(
                new OrderItem("SKU-1", "Teclado", 2, Money.of("10.00")),
                new OrderItem("SKU-2", "Monitor", 1, Money.of("150.50"))), createdAt);
    }

    @Test
    @DisplayName("Guarda una orden y la devuelve con los mismos datos")
    void savesAndFinds() {
        Order order = newOrder(T0);
        repository.save(order);
        flushAndClear();

        Order read = repository.findById(order.id()).orElseThrow();
        assertThat(read).isEqualTo(order);
        assertThat(read.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(read.items()).containsExactlyElementsOf(order.items());
        assertThat(read.total()).isEqualTo(Money.of("170.50"));
        assertThat(read.version()).as("la versión que puso la base de datos").isZero();
    }

    @Test
    @DisplayName("Guardar una orden leída y cambiada la actualiza")
    void updatesExisting() {
        Order order = newOrder(T0);
        repository.save(order);
        flushAndClear();

        Order read = repository.findById(order.id()).orElseThrow();
        read.confirm();
        repository.save(read);
        flushAndClear();

        assertThat(repository.findById(order.id()).orElseThrow().status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(repository.findAllOldestFirst()).hasSize(1);
    }

    @Test
    @DisplayName("findAllOldestFirst: de la más antigua a la más nueva")
    void listsOldestFirst() {
        Order newer = newOrder(T0.plusSeconds(60));
        Order older = newOrder(T0);
        repository.save(newer);
        repository.save(older);
        flushAndClear();

        assertThat(repository.findAllOldestFirst()).containsExactly(older, newer);
    }

    @Test
    @DisplayName("Guardar con una versión vieja lanza ConcurrentOrderModificationException, no la de Spring")
    void staleVersionIsTranslated() {
        Order order = newOrder(T0);
        repository.save(order);
        flushAndClear();

        Order first = repository.findById(order.id()).orElseThrow();   // lee v0
        flushAndClear();
        Order second = repository.findById(order.id()).orElseThrow();  // otra petición también lee v0

        first.confirm();
        repository.save(first);                                        // la primera guarda: v1
        flushAndClear();

        second.cancel();
        assertThatThrownBy(() -> repository.save(second))              // la segunda guarda con v0
                .isInstanceOf(ConcurrentOrderModificationException.class)
                .hasMessageContaining(order.id().value().toString());
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
