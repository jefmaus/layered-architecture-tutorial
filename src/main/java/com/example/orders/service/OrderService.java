package com.example.orders.service;

import com.example.orders.dto.CreateOrderRequest;
import com.example.orders.dto.OrderResponse;
import com.example.orders.exception.OrderNotFoundException;
import com.example.orders.mapper.OrderMapper;
import com.example.orders.model.Order;
import com.example.orders.model.OrderId;
import com.example.orders.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Capa: service.
 *
 * <p><b>Una clase, sin interfaz.</b> Solo hay una forma de gestionar órdenes, así que una
 * interfaz {@code OrderService} con una única {@code OrderServiceImpl} solo duplicaría las firmas.
 * El controller la inyecta igual ({@code OrderService}), Mockito la simula igual en los tests y
 * Spring le pone el proxy de {@code @Transactional} heredando de la clase. Si algún día hubiera
 * dos formas de hacerlo, se extrae la interfaz entonces. {@link NotificationService} sí es una
 * interfaz: detrás va algo externo (log hoy, email o SMS mañana) que sí tiene varias
 * implementaciones posibles.</p>
 *
 * <p>Recibe y devuelve DTOs: el controller nunca ve el model ni la entity.</p>
 *
 * <p>No sabe qué base de datos hay detrás. {@link OrderRepository} es una interfaz que habla en
 * {@link Order}: este service no ve {@code OrderEntity}, ni Spring Data, ni JPA. Cambiar de base
 * de datos es cambiar la implementación de esa interfaz, no esta clase.</p>
 *
 * <p>ORQUESTA, no decide. Cada método sigue los mismos pasos:</p>
 * <ol>
 *   <li>cargar la orden con el repository;</li>
 *   <li>pedirle al model que aplique la regla ({@code order.confirm()});</li>
 *   <li>guardarla con el repository;</li>
 *   <li>avisar al cliente si hace falta, <b>después del commit</b>;</li>
 *   <li>devolver un DTO.</li>
 * </ol>
 *
 * <p>Aquí no hay ningún {@code if (status == ...)}: esa decisión es del model. Si este service
 * empezara a decidir qué estados se pueden cambiar, el model se quedaría con datos y sin
 * comportamiento (el "modelo anémico").</p>
 *
 * <h2>Dos formas de abrir la transacción</h2>
 * <ul>
 *   <li>{@code @Transactional} en el método: Spring abre la transacción al entrar y hace commit
 *       al salir. Es lo normal y lo usan crear, consultar y listar.</li>
 *   <li>{@link TransactionTemplate}: la transacción dura lo que dura el bloque
 *       {@code transaction.execute(...)} y el commit ocurre al cerrarlo. Lo usan confirmar y
 *       cancelar, porque necesitan avisar al cliente <b>después</b> del commit.</li>
 * </ul>
 *
 * <p>¿Por qué no avisar dentro de un método {@code @Transactional}? Porque {@code save()} no es el
 * commit: el commit lo hace Spring cuando el método termina. Si el aviso saliera antes y el commit
 * fallara (base de datos caída, bloqueo, restricción), el cliente recibiría un aviso de algo que
 * no se guardó.</p>
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final NotificationService notificationService;
    private final TransactionTemplate transaction;

    /** Inyección por constructor: las dependencias son obligatorias y se ven en la firma. */
    public OrderService(OrderRepository orderRepository, NotificationService notificationService,
                            PlatformTransactionManager transactionManager) {
        this.orderRepository = orderRepository;
        this.notificationService = notificationService;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** @throws com.example.orders.exception.BusinessException si se rompe una regla de creación */
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        // Microsegundos: es la precisión que guarda la base de datos. Así el POST y el GET devuelven la misma fecha.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Order order = Order.create(request.customerId(), OrderMapper.toItems(request.items()), now);
        orderRepository.save(order);
        return OrderMapper.toResponse(order);
    }

    /** @throws com.example.orders.exception.OrderNotFoundException si no existe */
    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID id) {
        return OrderMapper.toResponse(load(id));
    }

    /** Todas las órdenes, de la más antigua a la más nueva. */
    @Transactional(readOnly = true)
    public List<OrderResponse> getAllOrders() {
        return orderRepository.findAllOldestFirst().stream()
                .map(OrderMapper::toResponse)
                .toList();
    }

    /**
     * @throws com.example.orders.exception.OrderNotFoundException     si no existe
     * @throws com.example.orders.exception.InvalidOrderStateException si no está PENDING
     * @throws com.example.orders.exception.ConcurrentOrderModificationException si otra petición la cambió a la vez
     */
    public OrderResponse confirmOrder(UUID id) {
        Order order = transaction.execute(status -> {               // abre la transacción
            Order loaded = load(id);                                 // 1. cargar
            loaded.confirm();                                        // 2. la regla la aplica el model
            orderRepository.save(loaded);                            // 3. guardar
            return loaded;
        });                                                          // ← COMMIT: ya está guardado
        try {
            notificationService.notifyOrderConfirmed(order);         // 4. avisar, después del commit
        } catch (RuntimeException e) {
            // La orden ya está confirmada y no se deshace: un fallo del aviso no puede convertir la respuesta en un error.
            log.error("La orden {} se confirmó, pero no se pudo avisar al cliente", order.id(), e);
        }
        return OrderMapper.toResponse(order);                        // 5. responder con un DTO
    }

    /**
     * @throws com.example.orders.exception.OrderNotFoundException     si no existe
     * @throws com.example.orders.exception.InvalidOrderStateException si ya está cancelada
     * @throws com.example.orders.exception.ConcurrentOrderModificationException si otra petición la cambió a la vez
     */
    public OrderResponse cancelOrder(UUID id) {
        Order order = transaction.execute(status -> {
            Order loaded = load(id);
            loaded.cancel();
            orderRepository.save(loaded);
            return loaded;
        });                                                          // ← COMMIT
        try {
            notificationService.notifyOrderCancelled(order);
        } catch (RuntimeException e) {
            log.error("La orden {} se canceló, pero no se pudo avisar al cliente", order.id(), e);
        }
        return OrderMapper.toResponse(order);
    }

    private Order load(UUID id) {
        return orderRepository.findById(new OrderId(id))
                .orElseThrow(() -> new OrderNotFoundException(id));
    }
}
