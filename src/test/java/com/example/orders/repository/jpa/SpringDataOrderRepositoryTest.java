package com.example.orders.repository.jpa;

import com.example.orders.entity.OrderEntity;
import com.example.orders.entity.OrderItemEmbeddable;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.OptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Test de la interfaz de Spring Data contra una base de datos real (H2). Solo se levanta JPA:
 * ni controller ni service. Comprueba lo que hace Spring Data, no reglas de negocio.
 */
@DataJpaTest
class SpringDataOrderRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private SpringDataOrderRepository repository;

    @Autowired
    private EntityManager entityManager;

    /** Una fila nueva (sin versión): save() hace INSERT. */
    private static OrderEntity row(UUID id, String status, Instant createdAt) {
        return row(id, status, createdAt, null);
    }

    /** Una fila que ya existe, con la versión que se leyó: save() hace UPDATE ... WHERE version = ?. */
    private static OrderEntity row(UUID id, String status, Instant createdAt, Long version) {
        return new OrderEntity(id, "customer-1", status, createdAt, List.of(
                new OrderItemEmbeddable("SKU-1", "Teclado", 2, new BigDecimal("10.00")),
                new OrderItemEmbeddable("SKU-2", "Monitor", 1, new BigDecimal("150.50"))), version);
    }

    @Test
    @DisplayName("Guarda la orden con sus líneas y la lee igual")
    void savesAndReads() {
        UUID id = UUID.randomUUID();
        repository.save(row(id, "PENDING", T0));
        flushAndClear();

        OrderEntity read = repository.findById(id).orElseThrow();
        assertThat(read.getStatus()).isEqualTo("PENDING");
        assertThat(read.getItems()).extracting(OrderItemEmbeddable::getProductId).containsExactly("SKU-1", "SKU-2");
        assertThat(read.getItems().get(1).getUnitPrice()).isEqualByComparingTo("150.50");
    }

    @Test
    @DisplayName("save() con un id que ya existe actualiza la fila: no la duplica")
    void saveWithSameIdUpdates() {
        UUID id = UUID.randomUUID();
        repository.save(row(id, "PENDING", T0));
        flushAndClear();

        Long readVersion = repository.findById(id).orElseThrow().getVersion();
        repository.save(row(id, "CONFIRMED", T0, readVersion));
        flushAndClear();

        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.findById(id)).get().extracting(OrderEntity::getStatus).isEqualTo("CONFIRMED");
        assertThat(repository.findById(id).orElseThrow().getItems()).hasSize(2);
    }

    @Test
    @DisplayName("@Version: la fila nace con versión 0 y cada UPDATE la sube en 1")
    void versionGrowsOnEachUpdate() {
        UUID id = UUID.randomUUID();
        repository.save(row(id, "PENDING", T0));
        flushAndClear();
        assertThat(repository.findById(id).orElseThrow().getVersion()).isZero();

        repository.save(row(id, "CONFIRMED", T0, 0L));
        flushAndClear();
        assertThat(repository.findById(id).orElseThrow().getVersion()).isEqualTo(1L);
    }

    @Test
    @DisplayName("@Version: guardar con una versión vieja falla en vez de pisar el cambio de otro")
    void staleVersionIsRejected() {
        UUID id = UUID.randomUUID();
        repository.save(row(id, "PENDING", T0));
        flushAndClear();

        // Alguien leyó la versión 0 y confirmó: la fila ya está en la versión 1.
        repository.save(row(id, "CONFIRMED", T0, 0L));
        flushAndClear();

        // Otro también había leído la versión 0 e intenta cancelar con ese dato viejo.
        assertThatThrownBy(() -> repository.saveAndFlush(row(id, "CANCELLED", T0, 0L)))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    @DisplayName("findAllByOrderByCreatedAtAsc: el nombre del método es la consulta")
    void derivedQueryOrdersByDate() {
        UUID newer = UUID.randomUUID();
        UUID older = UUID.randomUUID();
        repository.save(row(newer, "PENDING", T0.plusSeconds(60)));
        repository.save(row(older, "PENDING", T0));
        flushAndClear();

        assertThat(repository.findAllByOrderByCreatedAtAsc())
                .extracting(OrderEntity::getId)
                .containsExactly(older, newer);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
