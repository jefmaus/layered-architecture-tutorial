package com.example.orders.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Capa: entity. Es la tabla {@code orders}.
 *
 * <p>Refleja la base de datos y nada más: columnas, tipos y relaciones. No tiene reglas de
 * negocio; esas viven en {@code model.Order}. Tiene constructor vacío porque JPA lo exige para
 * crear el objeto al leer una fila.</p>
 *
 * <p>Solo la usa la implementación JPA del repository ({@code repository.jpa}). El service no la
 * ve: trabaja con {@code model.Order}. Nunca sale como JSON: el controller devuelve
 * {@code OrderResponse}. Es un detalle de JPA: con otra base de datos, esta clase se reemplaza.</p>
 *
 * <p>El estado se guarda como texto ({@code "PENDING"}) para que la tabla no dependa del orden de
 * las constantes del enum.</p>
 */
@Entity
@Table(name = "orders")
public class OrderEntity {

    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /**
     * Control de concurrencia (bloqueo optimista). El número de veces que se ha modificado la fila.
     *
     * <p>El problema que evita: dos peticiones leen la misma orden PENDING a la vez; una la
     * confirma y la otra la cancela. Sin versión, la que guarda última pisa a la otra sin enterarse
     * ("actualización perdida") y el cliente recibe dos avisos contradictorios.</p>
     *
     * <p>Con {@code @Version}, Hibernate escribe cada UPDATE así:</p>
     * <pre>
     *   UPDATE orders SET status = ?, version = 1 WHERE id = ? AND version = 0
     * </pre>
     * <p>Solo actualiza si la versión sigue siendo la que se leyó. Si otra petición ya la cambió,
     * el UPDATE no encuentra la fila, Hibernate lanza una excepción, la transacción hace rollback y
     * {@code GlobalExceptionHandler} responde 409. Nadie bloquea la fila mientras lee: el choque
     * solo se detecta al guardar (por eso se llama "optimista").</p>
     *
     * <p>{@code Long} y no {@code long}: {@code null} significa "orden nueva, aún sin fila". Así
     * Spring Data sabe que debe hacer INSERT; con un valor hace UPDATE comprobando la versión.
     * Este campo no lo toca nadie a mano: lo pone y lo incrementa Hibernate.</p>
     */
    @Version
    private Long version;

    /** Las líneas no tienen id propio: se guardan en la tabla {@code order_items} junto a su orden. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_items", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_number")
    private List<OrderItemEmbeddable> items = new ArrayList<>();

    /** Lo usa JPA al leer una fila. */
    protected OrderEntity() {
    }

    /** Una orden nueva: todavía no tiene versión porque aún no existe la fila. */
    public OrderEntity(UUID id, String customerId, String status, Instant createdAt, List<OrderItemEmbeddable> items) {
        this(id, customerId, status, createdAt, items, null);
    }

    /**
     * Una orden que ya existe. {@code version} debe ser la que se leyó de la base de datos: es la que
     * Hibernate pondrá en el {@code WHERE version = ?} para detectar si alguien la cambió entretanto.
     */
    public OrderEntity(UUID id, String customerId, String status, Instant createdAt,
                       List<OrderItemEmbeddable> items, Long version) {
        this.id = id;
        this.version = version;
        this.customerId = customerId;
        this.status = status;
        this.createdAt = createdAt;
        this.items = new ArrayList<>(items);
    }

    public UUID getId() {
        return id;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<OrderItemEmbeddable> getItems() {
        return items;
    }

    public Long getVersion() {
        return version;
    }
}
