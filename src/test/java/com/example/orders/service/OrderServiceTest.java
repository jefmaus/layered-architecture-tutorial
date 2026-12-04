package com.example.orders.service;

import com.example.orders.dto.CreateOrderRequest;
import com.example.orders.dto.OrderItemRequest;
import com.example.orders.dto.OrderResponse;
import com.example.orders.exception.BusinessException;
import com.example.orders.exception.InvalidOrderStateException;
import com.example.orders.exception.OrderNotFoundException;
import com.example.orders.model.Money;
import com.example.orders.model.Order;
import com.example.orders.model.OrderId;
import com.example.orders.model.OrderItem;
import com.example.orders.model.OrderStatus;
import com.example.orders.repository.OrderRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionSystemException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Test unitario del service: sin Spring y sin base de datos. El repository, el aviso y el gestor
 * de transacciones son mocks. Comprueba que el service ORQUESTA bien (carga, delega en el model,
 * guarda, hace commit y después avisa); las reglas en sí ya las prueba OrderTest.
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final UUID ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant CREATED = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private PlatformTransactionManager transactionManager;
    @InjectMocks
    private OrderService service;

    @Captor
    private ArgumentCaptor<Order> saved;
    @Captor
    private ArgumentCaptor<Order> notified;

    /** Una orden como la devolvería el repository al leerla. */
    private static Order stored(String status) {
        return Order.restore(new OrderId(ID), "customer-1",
                List.of(new OrderItem("SKU-1", "Teclado", 2, Money.of("10.00"))),
                OrderStatus.valueOf(status), CREATED, 0L);
    }

    @Test
    @DisplayName("createOrder: crea el model, lo guarda PENDING y devuelve el DTO")
    void createsOrder() {
        CreateOrderRequest request = new CreateOrderRequest("customer-42", List.of(
                new OrderItemRequest("SKU-1", "Teclado", 2, new BigDecimal("10.00")),
                new OrderItemRequest("SKU-2", "Monitor", 1, new BigDecimal("150.50"))));

        OrderResponse response = service.createOrder(request);

        verify(orderRepository).save(saved.capture());
        assertThat(saved.getValue().status()).isEqualTo(OrderStatus.PENDING);
        assertThat(saved.getValue().items()).hasSize(2);
        assertThat(response.id()).isEqualTo(saved.getValue().id().toString());
        assertThat(response.total()).isEqualByComparingTo("170.50");
    }

    @Test
    @DisplayName("createOrder: si el model rechaza la orden, no se guarda nada")
    void rejectedOrderIsNotSaved() {
        CreateOrderRequest empty = new CreateOrderRequest("customer-1", List.of());

        assertThatThrownBy(() -> service.createOrder(empty))
                .isInstanceOf(BusinessException.class)
                .hasMessage("La orden debe tener al menos una línea");
        verifyNoInteractions(orderRepository, notificationService);
    }

    @Test
    @DisplayName("getOrder: si el repository no la encuentra → OrderNotFoundException")
    void notFound() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.getOrder(ID))
                .isInstanceOf(OrderNotFoundException.class)
                .hasMessageContaining(ID.toString());
    }

    @Test
    @DisplayName("getAllOrders: convierte cada orden en DTO, en el orden del repository")
    void listsOrders() {
        Order other = Order.restore(OrderId.newId(), "customer-2",
                List.of(new OrderItem("SKU-9", "Cable", 1, Money.of("3.00"))),
                OrderStatus.CANCELLED, CREATED.plusSeconds(5), 0L);
        given(orderRepository.findAllOldestFirst()).willReturn(List.of(stored("PENDING"), other));

        assertThat(service.getAllOrders())
                .extracting(OrderResponse::customerId, OrderResponse::status)
                .containsExactly(tuple("customer-1", "PENDING"), tuple("customer-2", "CANCELLED"));
    }

    @Test
    @DisplayName("confirmOrder: guarda CONFIRMED, hace commit y DESPUÉS avisa")
    void confirms() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("PENDING")));

        OrderResponse response = service.confirmOrder(ID);

        assertThat(response.status()).isEqualTo("CONFIRMED");
        InOrder order = inOrder(orderRepository, transactionManager, notificationService);
        order.verify(orderRepository).save(saved.capture());
        order.verify(transactionManager).commit(any());
        order.verify(notificationService).notifyOrderConfirmed(notified.capture());
        assertThat(saved.getValue().status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(notified.getValue().status()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    @DisplayName("confirmOrder: si el commit falla, no se avisa")
    void noNotificationWhenCommitFails() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("PENDING")));
        willThrow(new TransactionSystemException("La base de datos rechazó el commit"))
                .given(transactionManager).commit(any());

        assertThatThrownBy(() -> service.confirmOrder(ID))
                .isInstanceOf(TransactionSystemException.class);
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("confirmOrder sobre una cancelada: el model la rechaza, rollback, no se guarda ni se avisa")
    void cannotConfirmCancelled() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("CANCELLED")));

        assertThatThrownBy(() -> service.confirmOrder(ID))
                .isInstanceOf(InvalidOrderStateException.class);
        verify(orderRepository, never()).save(any());
        verify(transactionManager).rollback(any());
        verify(transactionManager, never()).commit(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("cancelOrder: CONFIRMED → CANCELLED, commit y DESPUÉS avisa de la cancelación")
    void cancels() {
        given(orderRepository.findById(new OrderId(ID))).willReturn(Optional.of(stored("CONFIRMED")));

        OrderResponse response = service.cancelOrder(ID);

        assertThat(response.status()).isEqualTo("CANCELLED");
        InOrder order = inOrder(orderRepository, transactionManager, notificationService);
        order.verify(orderRepository).save(saved.capture());
        order.verify(transactionManager).commit(any());
        order.verify(notificationService).notifyOrderCancelled(any());
        assertThat(saved.getValue().status()).isEqualTo(OrderStatus.CANCELLED);
    }
}
