# layered-architecture-tutorial · Arquitectura en capas con Spring Boot

La arquitectura que trae casi cualquier proyecto Spring Boot: **Controller → Service → Repository → Entity**. Le añade una buena práctica que muchos proyectos se saltan: las reglas de negocio viven en un **model puro** (`Order`, `OrderItem`, `Money`, `OrderStatus`) y no en la entity ni en el service.

Es el mismo ejemplo de órdenes que [`hexagonal-architecture-tutorial`](https://github.com/jefmaus/hexagonal-architecture-tutorial) y [`clean-architecture-tutorial`](https://github.com/jefmaus/clean-architecture-tutorial): la misma API, las mismas reglas y los mismos errores. Así puedes comparar qué cambia de una arquitectura a otra y qué no.

> **Guía interactiva:** abre [`docs/guia-interactiva.html`](docs/guia-interactiva.html) en el navegador. Tiene un simulador de dependencias, el recorrido de una petición paso a paso, un laboratorio model vs entity, la comparativa con hexagonal y Clean y una autoevaluación.

![Las capas de layered-architecture-tutorial](docs/images/01-capas.svg)

---

## Índice

1. [Qué hay en el repositorio](#1-qué-hay-en-el-repositorio)
2. [Arrancar](#2-arrancar)
3. [La idea](#3-la-idea)
4. [De dónde viene](#4-de-dónde-viene)
5. [Estructura del proyecto](#5-estructura-del-proyecto)
6. [Capa por capa](#6-capa-por-capa)
7. [Model y entity: por qué son dos clases](#7-model-y-entity-por-qué-son-dos-clases)
8. [Recorrido de una petición](#8-recorrido-de-una-petición)
9. [Las reglas que vigila ArchUnit](#9-las-reglas-que-vigila-archunit)
10. [API](#10-api)
11. [Errores](#11-errores)
12. [Tests](#12-tests)
13. [Capas vs Hexagonal vs Clean](#13-capas-vs-hexagonal-vs-clean)
14. [Cuándo usarla](#14-cuándo-usarla)
15. [Errores frecuentes](#15-errores-frecuentes)
16. [Glosario](#16-glosario)
17. [Referencias](#17-referencias)

---

## 1. Qué hay en el repositorio

| Ruta | Qué es |
|---|---|
| `src/main/java` | La aplicación: 28 clases repartidas en 10 paquetes |
| `src/test/java` | 81 tests: model, mapper, service, controller, repository, integración y arquitectura |
| `docs/guia-interactiva.html` | Guía interactiva, un solo archivo HTML sin dependencias que instalar |
| `docs/images/` | Los dos diagramas de este README, en SVG |
| `requests.http` | Peticiones listas para la extensión REST Client de VS Code o el cliente HTTP de IntelliJ |
| `postman/` | La misma batería de peticiones como colección de Postman, con tests |

**Stack:** Java 21 · Spring Boot 4.1 · Spring Web MVC · Bean Validation · Spring Data JPA · H2 en memoria · springdoc-openapi · JUnit 5 · Mockito · AssertJ · ArchUnit.

## 2. Arrancar

```powershell
./mvnw spring-boot:run
```

| Qué | Dónde |
|---|---|
| API | http://localhost:8080/api/orders |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Consola H2 | http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:ordersdb`, usuario `sa`, sin contraseña) |
| Log | `logs/orders.log` (aquí aparecen los avisos al cliente) |

Al arrancar, `DemoDataLoader` crea dos órdenes de ejemplo: una confirmada y otra pendiente. Se desactiva con `app.demo-data.enabled=false`.

Para compilar y pasar todos los tests, incluidas las reglas de arquitectura:

```powershell
./mvnw verify
```

## 3. La idea

Cada capa tiene **un trabajo** y solo llama a la capa de **justo debajo**:

| Capa | Su trabajo | Sabe de | No sabe de |
|---|---|---|---|
| **controller** | Traducir HTTP ⇄ Java | HTTP, JSON, DTOs, el service | Repository, entity, model, transacciones |
| **service** | Orquestar una operación y abrir la transacción | La interfaz `OrderRepository`, model, mapper, DTOs | HTTP, JPA, entity, qué base de datos hay |
| **repository** | Leer y guardar órdenes | `OrderRepository`: solo el model. `repository/jpa`: entity, Spring Data | Reglas de negocio |
| **entity** | Reflejar las tablas | JPA | Todo lo demás |

Y al lado, sin capa propia en el diagrama clásico, el **model**: clases Java puras con las reglas de negocio. Lo usa el service, y no depende de nada: ni de Spring, ni de JPA, ni de la web.

El repository está partido en dos: el **contrato** (`repository/OrderRepository`, una interfaz de Java puro que habla en `Order`) y la **implementación** (`repository/jpa`, la única parte que sabe que hay JPA y H2). Ver [Cambiar de base de datos](#cambiar-de-base-de-datos).

```mermaid
flowchart TB
    client([Cliente HTTP]) -->|JSON| controller
    subgraph controller [controller]
        OC[OrderController]
        GEH[GlobalExceptionHandler]
    end
    subgraph service [service]
        OSI[OrderService]
        NS[[NotificationService]] -.implementa.- NSI[NotificationServiceImpl]
    end
    subgraph repository [repository]
        OR[[OrderRepository]]
        subgraph jpa [repository/jpa]
            JOR[JpaOrderRepository] --> SDR[[SpringDataOrderRepository]]
        end
        OR -.implementa.- JOR
    end
    subgraph entity [entity]
        OE[OrderEntity]
        OIE[OrderItemEmbeddable]
    end
    subgraph model [model · Java puro]
        O[Order] --- OI[OrderItem]
        O --- M[Money]
        O --- ST[OrderStatus]
    end
    OC --> OSI
    OSI --> OR
    OSI --> NS
    OSI -->|"order.confirm()"| O
    JOR -->|OrderEntityMapper| OE
    SDR --> OE
    OE -->|SQL| db[(H2)]
```

### La regla de oro

> **Las dependencias solo bajan.** El controller conoce al service; el service conoce al repository; el repository conoce a la entity. Nunca al revés, y nunca saltándose una capa.

Un controller que inyecta `OrderRepository` compila sin problemas. Por eso el proyecto tiene [`LayeredArchitectureTest`](src/test/java/com/example/orders/architecture/LayeredArchitectureTest.java): si alguien se salta una capa, `./mvnw verify` falla.

### La buena práctica que añade este proyecto

En muchos proyectos Spring la entity es la única clase de la orden: tiene `@Entity`, getters y setters, y las reglas acaban repartidas por los services (`if (order.getStatus() == ...)`). Es el **modelo anémico**.

Aquí hay dos clases:

- **`model/Order`**: la orden con sus reglas. Sin anotaciones, sin setters. Solo cambia de estado con `confirm()` y `cancel()`.
- **`entity/OrderEntity`**: la tabla `orders`. Solo columnas. Sin una sola regla.

`OrderEntityMapper` (en `repository/jpa`) copia los datos de una a otra. Es la misma separación que hacen hexagonal y Clean, sin el resto de la ceremonia.

## 4. De dónde viene

| Año | Quién | Qué aportó |
|---|---|---|
| 1968 | Edsger Dijkstra | El sistema operativo THE, construido en niveles: cada nivel solo usa los de debajo |
| Años 90 | Arquitectura cliente-servidor | Las «tres capas»: presentación, lógica de negocio y datos |
| 1996 | Buschmann y otros, *Pattern-Oriented Software Architecture* | El patrón **Layers** descrito formalmente |
| 2002 | Martin Fowler, *Patterns of Enterprise Application Architecture* | **Service Layer**, **Repository**, **Data Mapper**, **DTO** y la diferencia entre *Domain Model* y *Transaction Script* |
| 2003 | Eric Evans, *Domain-Driven Design* | Capas UI, Application, Domain e Infrastructure, con el dominio aislado |
| 2003 | Martin Fowler, artículo *AnemicDomainModel* | Pone nombre al antipatrón: objetos con datos y sin comportamiento |
| 2004 | Spring Framework 1.0 | Inyección de dependencias y transacciones declarativas |
| 2006 | JPA 1.0 | `@Entity` como estándar de Java para mapear tablas |
| 2007 | Spring 2.5 | Los estereotipos `@Controller` y `@Service` (`@Repository` llegó en Spring 2.0) |
| 2011 | Spring Data JPA 1.0 | Repositorios declarados como interfaces |
| 2014 | Spring Boot 1.0 | El esqueleto controller/service/repository se vuelve el estándar de facto |

## 5. Estructura del proyecto

```text
src/main/java/com/example/orders
├── LayeredArchitectureTutorialApplication.java      arranque de Spring Boot
├── controller/                        2  ── HTTP
│   ├── OrderController.java              @RestController
│   └── GlobalExceptionHandler.java       @RestControllerAdvice: excepción → código HTTP
├── dto/                               4  ── la forma del JSON
│   ├── CreateOrderRequest.java           entrada (Bean Validation: solo formato)
│   ├── OrderItemRequest.java
│   ├── OrderResponse.java                salida
│   └── OrderItemResponse.java
├── service/                           2
│   ├── OrderService.java                 clase (@Service): orquesta y abre la transacción. Sin interfaz
│   ├── NotificationService.java          interfaz: el aviso sí puede tener varias implementaciones
│   └── impl/                          1
│       └── NotificationServiceImpl.java  hoy escribe en el log
├── model/                             5  ── Java puro: las reglas de negocio
│   ├── Order.java                        confirm(), cancel(), total()
│   ├── OrderItem.java                    cantidad > 0, precio > 0
│   ├── Money.java                        nunca negativo, dos decimales
│   ├── OrderStatus.java                  qué cambios de estado se permiten
│   └── OrderId.java
├── exception/                         4  ── Java puro
│   ├── BusinessException.java            → 422
│   ├── ConcurrentOrderModificationException.java → 409 (la lanza repository.jpa)
│   ├── InvalidOrderStateException.java   → 409
│   └── OrderNotFoundException.java       → 404
├── mapper/                            1
│   └── OrderMapper.java                  dto ⇄ model
├── repository/                        1  ── el contrato: Java puro, habla en Order
│   ├── OrderRepository.java              interfaz que usa el service
│   └── jpa/                           3  ── la implementación: lo único que sabe que hay JPA
│       ├── JpaOrderRepository.java       @Repository: implementa OrderRepository
│       ├── SpringDataOrderRepository.java  extends JpaRepository (Spring Data la implementa)
│       └── OrderEntityMapper.java        entity ⇄ model
├── entity/                            2  ── las tablas
│   ├── OrderEntity.java                  @Entity → tabla orders
│   └── OrderItemEmbeddable.java          @Embeddable → tabla order_items
└── config/                            2
    ├── OpenApiConfig.java
    └── DemoDataLoader.java
```

**28 clases.** Hexagonal necesita 35 para lo mismo y Clean, 56. Las 3 de `repository/jpa` son el precio de poder cambiar de base de datos sin tocar el service.

## 6. Capa por capa

### controller

Traduce HTTP a una llamada al service. No captura excepciones, no abre transacciones y no conoce ni el repository ni el model.

```java
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;          // una clase: no hay interfaz que no aporte nada

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/{id}/confirm")
    public OrderResponse confirmOrder(@PathVariable UUID id) {
        return orderService.confirmOrder(id);
    }
}
```

`GlobalExceptionHandler` convierte cada excepción en su código HTTP en un solo sitio. Ver [Errores](#11-errores).

### dto

Records inmutables con la forma exacta del JSON. El de entrada valida el **formato** con Bean Validation: que cada campo llegue.

```java
public record OrderItemRequest(
        @NotBlank(message = "es obligatorio") String productId,
        @NotBlank(message = "es obligatorio") String productName,
        @NotNull(message = "es obligatorio") Integer quantity,
        @NotNull(message = "es obligatorio") BigDecimal unitPrice) {
}
```

Fíjate en lo que **no** hay: ni `@Positive` ni `@NotEmpty`. Que la cantidad sea mayor que cero o que la orden tenga líneas son reglas de negocio, y las comprueba el model. Así cada regla vive en un solo sitio: si falta un campo es un `400`; si el valor no tiene sentido para el negocio es un `422`.

### service

Una sola clase, `OrderService`, sin interfaz. El service **orquesta**: carga, le pide al model que aplique la regla, guarda y, ya guardado, avisa. No decide nada.

```java
@Service
public class OrderService {

    public OrderResponse confirmOrder(UUID id) {
        Order order = transaction.execute(status -> {               // abre la transacción
            Order loaded = load(id);                                 // 1. cargar
            loaded.confirm();                                        // 2. la regla la aplica el model
            orderRepository.save(loaded);                            // 3. guardar
            return loaded;
        });                                                          // ← COMMIT: ya está guardado
        notificationService.notifyOrderConfirmed(order);             // 4. avisar, después del commit
        return OrderMapper.toResponse(order);                        // 5. responder con un DTO
    }

    private Order load(UUID id) {
        return orderRepository.findById(new OrderId(id))             // el repository ya devuelve el model
                .orElseThrow(() -> new OrderNotFoundException(id));
    }
}
```

#### Por qué `OrderService` no tiene interfaz

La convención clásica de Spring es `OrderService` (interfaz) + `OrderServiceImpl` (clase). Con una sola implementación, la interfaz solo repite las firmas: cada método nuevo se escribe dos veces y Ctrl+clic desde el controller te lleva a una firma vacía en vez de al código. Nada de lo que justificaba la interfaz la necesita:

| Lo que se dice que necesita la interfaz | Sin interfaz |
|---|---|
| Simular el service en el test del controller | `@MockitoBean OrderService` simula la clase igual |
| El proxy de `@Transactional` | Spring Boot crea el proxy heredando de la clase (CGLIB) |
| Poder cambiar la implementación | Si un día hay dos, se extrae la interfaz entonces: el controller sigue inyectando `OrderService` |

**`NotificationService` sí es una interfaz**, con su `NotificationServiceImpl` en `service/impl`: detrás va algo externo (hoy el log, mañana un email o un SMS) que de verdad puede tener varias implementaciones, elegidas por configuración. La regla no es «siempre interfaz» ni «nunca interfaz»: una interfaz se justifica cuando hay o habrá varias implementaciones, o cuando marca la frontera con algo externo.

```java
// Antes                                              // Ahora
public interface OrderService {                       @Service
    OrderResponse confirmOrder(UUID id);              public class OrderService {
    // … las 5 firmas, repetidas                          public OrderResponse confirmOrder(UUID id) { … }
}                                                     }
@Service
public class OrderServiceImpl implements OrderService {
    @Override
    public OrderResponse confirmOrder(UUID id) { … }
}
```

(Simplificado: en el código real el aviso va dentro de un `try/catch`; se explica abajo.)

La transacción se abre en el service porque es quien sabe qué es «una operación». Hay dos formas y este service usa las dos:

| Forma | Cuándo se hace el commit | La usan |
|---|---|---|
| `@Transactional` en el método | Al terminar el método (lo hace Spring) | `createOrder`, `getOrder`, `getAllOrders` |
| `transaction.execute(...)` (`TransactionTemplate`) | Al cerrar el bloque `execute` | `confirmOrder`, `cancelOrder` |

#### Por qué confirmar y cancelar no usan `@Transactional`

Porque avisan al cliente, y **`save()` no es el commit**. `save()` le entrega el cambio a JPA, que lo envía a la base de datos al final; con `@Transactional` el commit ocurre cuando el método ya terminó. Si el aviso estuviera dentro del método, el orden real sería:

```
save(...)                → el UPDATE queda pendiente
notifyOrderConfirmed()   → el email sale
fin del método           → flush + commit        ← si falla aquí, rollback… pero el email ya salió
```

Con `TransactionTemplate` el commit ocurre al cerrar el bloque `execute`, y el aviso va en la línea siguiente:

| Qué falla | Resultado |
|---|---|
| El commit (base de datos caída, bloqueo, restricción) | La excepción sale de `execute`, el aviso no llega a ejecutarse: **no se avisa a nadie** |
| El aviso (servidor de correo caído) | La orden **queda confirmada** (el commit ya pasó). El `try/catch` registra el error en el log y la petición responde 200 |

Si mañana hay que hacer algo más después del commit (escribir un log de auditoría, enviar un SMS), se añade otra línea después del bloque `execute`.

Lo prueban `OrderServiceTest` (el orden guardar → commit → avisar, y que si el commit falla no se avisa) y `NotificationAfterCommitIntegrationTest` (con Spring: cuando se avisa ya no hay transacción abierta; si el aviso falla, la orden sigue confirmada). Lo que esto no cubre: si la aplicación se cae justo entre el commit y el aviso, el aviso se pierde; para garantizarlo se usa el patrón *Transactional Outbox*.

### model

Java puro: ni Spring, ni JPA, ni Jackson. Aquí están todas las reglas.

```java
public class Order {

    public static Order create(String customerId, List<OrderItem> items, Instant createdAt) {
        if (customerId == null || customerId.isBlank()) {
            throw new BusinessException("La orden debe tener un cliente");
        }
        if (items == null || items.isEmpty()) {
            throw new BusinessException("La orden debe tener al menos una línea");
        }
        return new Order(OrderId.newId(), customerId, items, OrderStatus.PENDING, createdAt);
    }

    public void confirm() { changeStatusTo(OrderStatus.CONFIRMED); }
    public void cancel()  { changeStatusTo(OrderStatus.CANCELLED); }

    public Money total() {
        return items.stream().map(OrderItem::subtotal).reduce(Money.ZERO, Money::add);
    }

    private void changeStatusTo(OrderStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidOrderStateException(id.value(), status.name(), target.name());
        }
        status = target;
    }
}
```

Los cambios de estado permitidos:

```mermaid
stateDiagram-v2
    [*] --> PENDING : Order.create()
    PENDING --> CONFIRMED : confirm()
    PENDING --> CANCELLED : cancel()
    CONFIRMED --> CANCELLED : cancel()
    CANCELLED --> [*]
```

### exception

Cuatro excepciones en Java puro. Guardan los estados como texto (`"CONFIRMED"`), no como `OrderStatus`: así el paquete exception no depende del model y el controller puede leerlas sin conocer el model.

### mapper

Hay dos mappers, cada uno junto a lo que traduce. Solo copian datos.

```text
mapper/OrderMapper              (API ⇄ model)
  CreateOrderRequest ──toItems()────▶ List<OrderItem>
  Order              ──toResponse()─▶ OrderResponse

repository/jpa/OrderEntityMapper (base de datos ⇄ model; no es pública)
  OrderEntity        ──toModel()────▶ Order
  Order              ──toEntity()───▶ OrderEntity
```

La conversión de la tabla vive con la tabla: si cambias de base de datos, cambias ese mapper junto con el resto de `repository/jpa`, y `OrderMapper` no se entera.

Están escritos a mano para que se vea qué hacen. En un proyecto grande los genera [MapStruct](https://mapstruct.org/).

### repository

Dos partes. El **contrato**, que es lo único que ve el service: una interfaz de Java puro que habla en `Order`.

```java
public interface OrderRepository {

    Optional<Order> findById(OrderId id);
    List<Order> findAllOldestFirst();
    void save(Order order);
}
```

Y la **implementación JPA**, en `repository/jpa`:

```java
@Repository
public class JpaOrderRepository implements OrderRepository {

    private final SpringDataOrderRepository jpa;   // extends JpaRepository<OrderEntity, UUID>

    public Optional<Order> findById(OrderId id) {
        return jpa.findById(id.value()).map(OrderEntityMapper::toModel);
    }

    public void save(Order order) {
        jpa.save(OrderEntityMapper.toEntity(order));
    }
    // ...
}
```

`SpringDataOrderRepository` es la interfaz de siempre: Spring Data escribe la implementación al arrancar y el nombre del método es la consulta (`findAllByOrderByCreatedAtAsc`).

#### Cambiar de base de datos

El service depende de `OrderRepository`, no de JPA. Para pasar a MongoDB, a JDBC a mano o a una API externa:

1. Crea un paquete nuevo (por ejemplo `repository/mongo`) con una clase que implemente `OrderRepository` y su propio mapper.
2. Borra `repository/jpa` y `entity` (o desactívalos con un perfil de Spring si quieres conservar los dos).
3. Copia `JpaOrderRepositoryTest` para la nueva implementación: es la prueba de que cumple el contrato.

No cambian el service, el model, el controller, los DTO ni sus tests. ArchUnit lo garantiza: el service no puede importar nada de `repository.jpa`, `entity`, Spring Data ni JPA (reglas 4 y 5).

La única condición que la nueva implementación debe respetar es el control de concurrencia: si otra petición cambió la orden desde que se leyó, `save` debe lanzar `ConcurrentOrderModificationException` (de `exception/`, Java puro). Es una excepción propia a propósito: `JpaOrderRepository` atrapa la de Spring (`OptimisticLockingFailureException`) y la traduce, así que ni el service ni el controller importan nada de `org.springframework.dao` (regla 19). Un adaptador nuevo, sea Mongo, JDBC o HTTP, solo lanza la propia (ver `@Version` más abajo).

### entity

Las tablas. Solo columnas, un constructor vacío (JPA lo necesita para leer filas) y getters.

```java
@Entity
@Table(name = "orders")
public class OrderEntity {

    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Column(nullable = false, length = 20)
    private String status;                       // texto, no el enum: la tabla no depende del orden de las constantes

    @Version
    private Long version;                        // control de concurrencia: ver abajo

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_items", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_number")
    private List<OrderItemEmbeddable> items = new ArrayList<>();

    protected OrderEntity() {
    }
}
```

#### `@Version`: dos peticiones a la vez sobre la misma orden

Sin control de concurrencia puede pasar esto (*actualización perdida*):

| | Petición A: confirmar | Petición B: cancelar |
|---|---|---|
| 1 | Lee la orden: `PENDING` | |
| 2 | | Lee la orden: `PENDING` |
| 3 | `confirm()` ✔ y guarda `CONFIRMED` | |
| 4 | | `cancel()` ✔ (vio `PENDING`) y guarda `CANCELLED` encima |

La confirmación desaparece sin que nadie dé un error, y el cliente recibe dos avisos contradictorios. Las reglas del model no lo evitan porque cada petición vio `PENDING`.

`@Version` es un número que Hibernate sube en cada cambio y comprueba al guardar:

```sql
UPDATE orders SET status = 'CANCELLED', version = 1 WHERE id = ? AND version = 0
```

Si A ya subió la fila a la versión 1, el UPDATE de B no encuentra `version = 0`, Hibernate lanza `OptimisticLockingFailureException`, `JpaOrderRepository` la traduce a `ConcurrentOrderModificationException` (usa `saveAndFlush` para que el UPDATE se ejecute dentro de su `try/catch`), la transacción de B hace rollback (no guarda ni avisa) y `GlobalExceptionHandler` responde **409**. Si B reintenta, lee `CONFIRMED` y decide con el estado real. Se llama *bloqueo optimista* porque nadie bloquea la fila al leer: el choque solo se detecta al guardar.

Para que funcione, la versión leída tiene que llegar intacta al guardar: viaja de `OrderEntity` a `Order` (`order.version()`) y de vuelta en `OrderEntityMapper`. El model no la usa para ninguna regla; solo la transporta. Una orden nueva tiene versión `null`, y así Spring Data sabe que debe hacer INSERT. Lo prueban `ConcurrentUpdateIntegrationTest` (dos peticiones chocando de verdad) y `SpringDataOrderRepositoryTest`.

Ojo con la diferencia: la anotación `@Version` está en `OrderEntity`, que es quien la usa. En `Order` hay solo un campo `version` sin anotaciones que lleva el número de ida y vuelta.

## 7. Model y entity: por qué son dos clases

En este proyecto las palabras significan lo que se suele entender en Spring:

| Palabra | Qué es aquí | Ejemplo |
|---|---|---|
| **entity** | La **tabla**: una clase con `@Entity` que refleja la base de datos | `OrderEntity` → tabla `orders` |
| **model** | La **clase pura** con las reglas de negocio | `Order` |
| **DTO** | La forma del **JSON** que entra o sale | `CreateOrderRequest`, `OrderResponse` |

![Las tres formas de una orden](docs/images/02-model-vs-entity.svg)

¿Por qué no poner `confirm()` en `OrderEntity` y ahorrarse el mapper?

1. **JPA necesita un constructor vacío y poder rellenar los campos.** Con eso, cualquier clase puede construir una orden sin líneas o cambiarle el estado sin pasar por las reglas.
2. **La tabla y el negocio cambian por motivos distintos.** Partir una columna, añadir un índice o desnormalizar un total no debería tocar las reglas, y al revés.
3. **El model se prueba sin nada.** `OrderTest` corre en milisegundos: sin Spring, sin H2, sin mocks.

El precio es `OrderEntityMapper`: unas 50 líneas que copian datos. Para un CRUD sin reglas no compensa (ver [Cuándo usarla](#14-cuándo-usarla)); para una orden con estados, sí.

> **Vocabulario de otras arquitecturas.** En Clean Architecture la clase pura se llama *Entity*, y en DDD y hexagonal suele ir en `domain/model`. Es la misma idea que el `model` de aquí. La clase con `@Entity`, la tabla, siempre va fuera en las tres.

## 8. Recorrido de una petición

`POST /api/orders/{id}/confirm`:

```mermaid
sequenceDiagram
    autonumber
    actor C as Cliente
    participant OC as OrderController
    participant OS as OrderService
    participant OR as OrderRepository (JpaOrderRepository)
    participant O as Order (model)
    participant NS as NotificationService
    participant M as OrderMapper
    C->>OC: POST /api/orders/{id}/confirm
    OC->>OS: confirmOrder(id)
    Note over OS: transaction.execute: empieza la transacción
    OS->>OR: findById(orderId)
    Note over OR: lee OrderEntity y la convierte con OrderEntityMapper
    OR-->>OS: Order (PENDING)
    OS->>O: confirm()
    Note over O: PENDING → CONFIRMED ✔
    OS->>OR: save(order)
    Note over OR: la convierte en OrderEntity y la guarda
    Note over OS: se cierra el bloque execute → COMMIT
    OS->>NS: notifyOrderConfirmed(order)
    OS->>M: toResponse(order)
    OS-->>OC: OrderResponse
    OC-->>C: 200 OK + JSON
```

Si la orden ya estaba confirmada, en el paso 7 `Order` lanza `InvalidOrderStateException`. El service no la captura, la transacción hace rollback y `GlobalExceptionHandler` responde `409 Conflict`. No se guarda nada y no se avisa a nadie.

## 9. Las reglas que vigila ArchUnit

[`LayeredArchitectureTest`](src/test/java/com/example/orders/architecture/LayeredArchitectureTest.java) tiene 19 reglas que se comprueban en cada `./mvnw verify`:

| # | Regla | Por qué |
|---|---|---|
| 1 | Cada capa solo usa las que tiene permitidas (ver matriz abajo) | Controller → Service → Repository → Entity, sin saltos ni llamadas hacia arriba |
| 2 | El controller no depende de repository, entity ni model | Habla con el service y con DTOs |
| 3 | El controller no depende de `service.impl` | Ahí están las implementaciones de interfaces (como `NotificationServiceImpl`): detalles que el controller no necesita |
| 4 | El service no depende de `repository.jpa`, `entity`, Spring Data ni JPA | Usa la interfaz `OrderRepository`: así la base de datos se puede cambiar sin tocarlo |
| 5 | El paquete `repository` solo tiene interfaces que dependen de Java y del model | El contrato no deja entrar ninguna base de datos |
| 6 | El model solo depende de Java (y de exception) | Las reglas de negocio no dependen de frameworks |
| 7 | Las excepciones solo dependen de Java | Las lanza el model y las lee el controller |
| 8 | El model no tiene métodos `set…` | El estado solo cambia con `confirm()` o `cancel()` |
| 9 | Los `@RestController` viven en `controller` y terminan en `Controller` | Se encuentran sin buscar |
| 10 | Las clases del paquete `service` llevan `@Service` | `OrderService` es una clase sin interfaz; las interfaces con varias implementaciones (`NotificationService`) tienen la suya en `service.impl` |
| 11 | Las clases de `service.impl` llevan `@Service` y terminan en `Impl` | Implementan una interfaz de `service` |
| 12 | Las interfaces de Spring Data solo viven en `repository.jpa` | Son la implementación, no el contrato |
| 13 | Las clases de `entity` llevan `@Entity` o `@Embeddable` | Ese paquete es solo para tablas |
| 14 | JPA (`jakarta.persistence`) solo aparece en entity y repository | Las anotaciones de tablas no se cuelan en el resto |
| 15 | Los DTO son records | Solo transportan datos |
| 16 | `@Transactional` en clases solo dentro de `service` | La transacción la abre quien sabe qué es una operación |
| 17 | `@Transactional` en métodos solo dentro de `service` | Ídem |
| 18 | Nada de inyección por campo (`@Autowired` en un atributo) | Con constructor, las dependencias son obligatorias y los tests no necesitan Spring |
| 19 | `controller` y `service` no dependen de `org.springframework.dao` | Los errores de persistencia se traducen en `repository.jpa` a excepciones propias (`exception`) |

**Quién puede usar a quién** (regla 1):

| Capa | La pueden usar |
|---|---|
| controller | nadie |
| config | nadie |
| service | controller, config |
| repository | service |
| mapper | service |
| entity | repository (solo `repository.jpa`) |
| model | service, mapper, repository |
| dto | controller, service, mapper, config |
| exception | model, service, controller, repository |

### Cuándo se ejecutan

ArchUnit es una librería de pruebas: las reglas solo se evalúan cuando se ejecutan los tests. Qué comando las corre:

| Comando | ¿Corre ArchUnit? |
|---|---|
| `./mvnw test`, `./mvnw verify`, `./mvnw package`, `./mvnw install` | Sí: si una regla falla, el build termina con error |
| `./mvnw spring-boot:run`, botón Run del IDE | No: compila y arranca, aunque haya una violación |

Por eso una violación (por ejemplo, un controller que inyecta un repository) puede pasar desapercibida al levantar la app y solo aparecer al lanzar los tests o el CI. Ejecuta `./mvnw test` antes de dar un cambio por bueno.

### Así se ve cuando alguien se salta una capa

Un `ShortcutController` que inyecta `OrderRepository` para contar órdenes. El build falla con este mensaje (real, recortado):

```text
Architecture Violation [Priority: MEDIUM] - Rule 'no classes that reside in a package '..controller..'
should depend on classes that reside in any package ['..repository..', '..entity..', '..model..'],
because el controller habla con el service y con DTOs; el resto está detrás del service' was violated (3 times):
Constructor <com.example.orders.controller.ShortcutController.<init>(com.example.orders.repository.OrderRepository)> has parameter of type <com.example.orders.repository.OrderRepository> in (ShortcutController.java:0)
Field <com.example.orders.controller.ShortcutController.orderRepository> has type <com.example.orders.repository.OrderRepository> in (ShortcutController.java:0)
Method <com.example.orders.controller.ShortcutController.count()> calls method <com.example.orders.repository.OrderRepository.count()> in (ShortcutController.java:18)
```

## 10. API

| Método | Ruta | Qué hace | Respuesta |
|---|---|---|---|
| `POST` | `/api/orders` | Crea una orden | `201 Created` + cabecera `Location` |
| `GET` | `/api/orders` | Lista todas, de la más antigua a la más nueva | `200 OK` |
| `GET` | `/api/orders/{id}` | Una orden | `200 OK` |
| `POST` | `/api/orders/{id}/confirm` | `PENDING → CONFIRMED` | `200 OK` |
| `POST` | `/api/orders/{id}/cancel` | `PENDING` o `CONFIRMED → CANCELLED` | `200 OK` |

Crear una orden:

```http
POST /api/orders
Content-Type: application/json

{
  "customerId": "customer-42",
  "items": [
    { "productId": "SKU-1", "productName": "Teclado", "quantity": 2, "unitPrice": 10.00 },
    { "productId": "SKU-2", "productName": "Monitor", "quantity": 1, "unitPrice": 150.50 }
  ]
}
```

Respuesta (`201 Created`):

```json
{
  "id": "d114b580-4e78-46f0-97ba-2da73be8e5b6",
  "customerId": "customer-42",
  "status": "PENDING",
  "items": [
    { "productId": "SKU-1", "productName": "Teclado", "quantity": 2, "unitPrice": 10.00, "subtotal": 20.00 },
    { "productId": "SKU-2", "productName": "Monitor", "quantity": 1, "unitPrice": 150.50, "subtotal": 150.50 }
  ],
  "total": 170.50,
  "createdAt": "2026-12-02T22:32:37.114501Z"
}
```

`subtotal` y `total` los calcula el model (`OrderItem.subtotal()`, `Order.total()`); el mapper solo los copia al DTO.

Todas las peticiones, incluidos los errores, están en [`requests.http`](requests.http) y en la [colección de Postman](postman/layered-architecture-tutorial.postman_collection.json).

## 11. Errores

Todas las respuestas de error usan `ProblemDetail` (RFC 9457). Cada error nace en una capa distinta:

| Código | Cuándo | Lo lanza | Lo traduce |
|---|---|---|---|
| `400` | Falta un campo del JSON | Bean Validation, antes de llegar al controller | `GlobalExceptionHandler` |
| `400` | El id no es un UUID | Spring MVC | `GlobalExceptionHandler` |
| `400` | El cuerpo no es un JSON válido | Spring MVC | `GlobalExceptionHandler` |
| `404` | La orden no existe | `OrderService` (`OrderNotFoundException`) | `GlobalExceptionHandler` |
| `409` | Cambio de estado no permitido | `Order` (`InvalidOrderStateException`) | `GlobalExceptionHandler` |
| `409` | Otra petición cambió la orden a la vez | `JpaOrderRepository`, por `@Version` (`ConcurrentOrderModificationException`) | `GlobalExceptionHandler` |
| `422` | Regla de negocio: sin líneas, cantidad 0, precio 0… | `Order`, `OrderItem`, `Money` (`BusinessException`) | `GlobalExceptionHandler` |
| `500` | Cualquier otra cosa | Quien sea | `GlobalExceptionHandler` (mensaje genérico, traza en el log) |

`400`, faltan campos:

```json
{
  "title": "Petición inválida",
  "status": 400,
  "detail": "Uno o más campos no son válidos",
  "instance": "/api/orders",
  "errors": {
    "items[0].productId": "es obligatorio",
    "items[0].quantity": "es obligatorio",
    "customerId": "es obligatorio"
  }
}
```

`409`, confirmar una orden ya confirmada:

```json
{
  "title": "Cambio de estado no permitido",
  "status": 409,
  "detail": "La orden d114b580-4e78-46f0-97ba-2da73be8e5b6 no puede pasar de CONFIRMED a CONFIRMED",
  "instance": "/api/orders/d114b580-4e78-46f0-97ba-2da73be8e5b6/confirm",
  "currentStatus": "CONFIRMED",
  "targetStatus": "CONFIRMED"
}
```

`422`, cantidad cero (el campo llegó, así que el DTO lo deja pasar; lo rechaza `OrderItem`):

```json
{
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "La cantidad debe ser mayor que cero (producto SKU-1)",
  "instance": "/api/orders"
}
```

## 12. Tests

```powershell
./mvnw test
```

| Clase | Qué prueba | Tests | ¿Spring? |
|---|---|---:|---|
| `model/OrderTest` | Creación, cambios de estado, total, igualdad | 9 | No |
| `model/OrderItemTest` | Subtotal, cantidad, precio, producto | 4 | No |
| `model/MoneyTest` | Igualdad, aritmética, negativos, redondeo | 4 | No |
| `model/OrderStatusTest` | La tabla completa de transiciones (parametrizado 3 × 3) | 9 | No |
| `mapper/OrderMapperTest` | DTO ⇄ model: totales en la respuesta, reglas al leer las líneas | 2 | No |
| `repository/jpa/OrderEntityMapperTest` | model ⇄ entity sin pérdidas (también la versión) | 3 | No |
| `service/OrderServiceTest` | La orquestación, con repository, aviso y transacciones simulados (Mockito): el aviso va después del commit | 8 | No |
| `controller/OrderControllerTest` | HTTP ⇄ service y cada código de error (`@WebMvcTest`) | 10 | Solo MVC |
| `repository/jpa/SpringDataOrderRepositoryTest` | Guardar, actualizar, consulta derivada y `@Version` (`@DataJpaTest`) | 5 | Solo JPA + H2 |
| `repository/jpa/JpaOrderRepositoryTest` | La implementación JPA cumple el contrato `OrderRepository` (también traduce el choque de versión) | 4 | Solo JPA + H2 |
| `OrderFlowIntegrationTest` | El ciclo de vida completo por HTTP (`@SpringBootTest`) | 3 | Completo |
| `NotificationAfterCommitIntegrationTest` | Cuando se avisa, la transacción ya terminó; si el aviso falla, la orden sigue confirmada | 2 | Completo |
| `ConcurrentUpdateIntegrationTest` | Dos peticiones cambian la misma orden a la vez: la segunda choca y no pisa a la primera | 1 | Completo |
| `architecture/LayeredArchitectureTest` | Las 19 reglas de capas | 19 | No |
| **Total** | | **83** | 58 sin Spring |

La pirámide queda bien de forma natural: como las reglas están en el model, la mayoría de los tests no necesitan levantar nada.

## 13. Capas vs Hexagonal vs Clean

Los tres proyectos tienen la misma API y las mismas reglas. Lo que cambia es **hacia dónde apuntan las dependencias** y cuántas piezas hay alrededor del model.

| | **Capas** (este) | **Hexagonal** | **Clean** |
|---|---|---|---|
| Clases en `src/main` | **27** | 35 | 56 |
| Dirección de las dependencias | Hacia **abajo**: el service depende del repository (una interfaz de Java puro) | Hacia el **centro**: el núcleo define puertos y los adaptadores los implementan | Hacia **dentro**, anillo a anillo |
| ¿El service conoce JPA? | No: usa la interfaz `OrderRepository`; JPA queda en `repository/jpa` | No: usa `OrderRepositoryPort` | No: usa `OrderGateway` |
| ¿El service conoce los DTOs web? | **Sí**: recibe `CreateOrderRequest` | No: recibe un `Command` | No: recibe un Request Model |
| Model puro con las reglas | Sí | Sí (`domain/model`) | Sí (`entities`) |
| Quién formatea la respuesta | El mapper | El mapper web | Un Presenter |
| Cambiar JPA por MongoDB toca | Solo `repository/jpa` y `entity` | Solo el adaptador de persistencia | Solo los anillos 3 y 4 |
| Probar el service sin base de datos | Mock del repository (Mockito) | Un fake del puerto | Un fake del gateway |
| Curva de aprendizaje | Baja: es lo que trae cualquier tutorial | Media | Alta |

La misma operación, confirmar una orden, en los tres:

```java
// Capas: el service usa la interfaz OrderRepository (no sabe que existe JPA) y el mapper de DTOs
public OrderResponse confirmOrder(UUID id) {
    Order order = transaction.execute(status -> {
        Order loaded = load(id);
        loaded.confirm();
        orderRepository.save(loaded);
        return loaded;
    });                                                 // commit
    notificationService.notifyOrderConfirmed(order);    // aviso, ya guardado
    return OrderMapper.toResponse(order);
}

// Hexagonal: el servicio usa un puerto (interfaz del núcleo); no sabe que existe JPA
public Order confirmOrder(OrderId id) {
    Order order = orderRepository.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    order.confirm();
    Order saved = orderRepository.save(order);
    orderNotification.notifyOrderConfirmed(saved);
    return saved;
}

// Clean: el Interactor habla con un Gateway y entrega el resultado a un Presenter
public void execute(ConfirmOrderRequest request, OrderDetailsOutputBoundary presenter) {
    Order order = orders.findById(OrderId.from(request.orderId()))
            .orElseThrow(() -> new OrderNotFoundException(request.orderId()));
    order.confirm();
    orders.save(order);
    notifier.orderConfirmed(order);
    presenter.present(OrderDetails.from(order));
}
```

Las tres líneas del medio son idénticas: `order.confirm()`. **La regla vive en el model en los tres proyectos.** Lo que cambia es lo de alrededor.

## 14. Cuándo usarla

**Úsala** cuando:

- Es un servicio pequeño o mediano con un solo canal de entrada (una API REST).
- Te basta con poder cambiar la base de datos: eso ya lo da la interfaz `OrderRepository`.
- El equipo ya conoce Spring y quieres que cualquiera entienda el proyecto el primer día.
- Necesitas entregar rápido sin renunciar a tener las reglas en un sitio.

**Plantéate hexagonal** cuando:

- Hay varios canales de entrada (REST, mensajería, tareas programadas) que llaman a la misma lógica.
- Necesitas varias persistencias o integraciones externas a la vez, y que la aplicación no reciba DTOs web.
- El núcleo debe poder probarse sin Mockito ni Spring.

**Y para un CRUD sin reglas** (dar de alta, editar, borrar, sin estados ni cálculos), el model y el mapper sobran: controller → service → repository → entity con DTOs es suficiente.

## 15. Errores frecuentes

| Error | Qué pasa | Cómo se hace aquí |
|---|---|---|
| Devolver la entity como JSON | Cambiar una columna rompe a los clientes; con relaciones perezosas aparecen `LazyInitializationException` o ciclos infinitos | El controller devuelve `OrderResponse` |
| Reglas en el service (`if (order.getStatus() == …)`) | El model se queda sin comportamiento (modelo anémico) y la regla se repite en cada service | `order.confirm()`; el `if` está en `Order` |
| Reglas en la entity con setters públicos | Cualquiera puede saltarse la regla con `setStatus(...)` | `Order` no tiene setters; `OrderEntity` no tiene reglas |
| El controller inyecta el repository | Se salta la transacción, las reglas y el aviso | ArchUnit lo prohíbe (regla 2) |
| `@Transactional` en el controller | La operación solo es atómica cuando entra por HTTP; un job o un listener que llame al service va sin transacción | Solo en el service (reglas 16 y 17) |
| Avisar (email, mensaje) dentro de un método `@Transactional` | El commit ocurre al terminar el método: si falla, el cliente ya recibió el aviso de un cambio que no se guardó | `TransactionTemplate`: commit primero, aviso después |
| Inyección con `@Autowired` en el campo | Dependencias ocultas; el test necesita Spring o reflexión | Constructor (regla 18) |
| Repetir validaciones en el DTO y en el model | Dos sitios que mantener que acaban diciendo cosas distintas | El DTO valida formato; el model, negocio |
| `open-in-view: true` (el valor por defecto) | Consultas SQL lanzadas desde el controller sin que nadie lo note | `spring.jpa.open-in-view: false` |
| Sin control de concurrencia | Dos peticiones a la vez sobre la misma fila: la última pisa a la primera sin error (actualización perdida) | `@Version` en `OrderEntity` → 409 al segundo |
| Una interfaz por cada service aunque solo haya una implementación | Firmas duplicadas y Ctrl+clic lleva a una interfaz vacía | `OrderService` es una clase; `NotificationService` sí es interfaz porque tendrá varias |
| Un `OrderService` de 2 000 líneas | Todo lo relacionado con órdenes acaba en una clase | Si crece, se parte por caso de uso (`ConfirmOrderService`…) |

## 16. Glosario

| Término | Significado |
|---|---|
| **Capa (layer)** | Grupo de clases con una responsabilidad que solo usa la capa de debajo |
| **Controller** | Recibe la petición HTTP y devuelve la respuesta |
| **Service** | Orquesta una operación completa y delimita la transacción |
| **Repository** | Acceso a datos. Aquí, una interfaz de Java puro (el contrato) y una implementación con Spring Data JPA |
| **Entity** | Clase con `@Entity` que refleja una tabla |
| **Model** | Clase pura con las reglas de negocio |
| **DTO** | *Data Transfer Object*: la forma del JSON que entra o sale |
| **Mapper** | Copia datos entre DTO, model y entity |
| **Commit / rollback** | Confirmar o deshacer los cambios de una transacción de base de datos (no tiene que ver con git) |
| **`TransactionTemplate`** | Clase de Spring para abrir y cerrar una transacción en un bloque de código; el commit ocurre al terminar el bloque |
| **Bloqueo optimista (`@Version`)** | Detectar al guardar que otra transacción cambió la fila desde que se leyó, comparando un número de versión |
| **Modelo anémico** | Clases con datos y sin comportamiento; las reglas acaban en los services |
| **Transaction Script** | Organizar la lógica como un procedimiento por operación, sin model (Fowler, 2002) |
| **ProblemDetail** | Formato estándar de errores HTTP en JSON (RFC 9457) |
| **ArchUnit** | Librería que comprueba reglas de arquitectura como tests de JUnit |

## 17. Referencias

- Martin Fowler, *Patterns of Enterprise Application Architecture*, 2002. Capítulos *Layering*, *Service Layer*, *Repository*, *Data Mapper*, *Data Transfer Object*.
- Martin Fowler, [*AnemicDomainModel*](https://martinfowler.com/bliki/AnemicDomainModel.html), 2003.
- Eric Evans, *Domain-Driven Design*, 2003. Capítulo 4, *Isolating the Domain*.
- Frank Buschmann y otros, *Pattern-Oriented Software Architecture, Volume 1*, 1996. Patrón *Layers*.
- [Spring Data JPA, consultas derivadas del nombre del método](https://docs.spring.io/spring-data/jpa/reference/jpa/query-methods.html)
- [Spring Framework, gestión declarativa de transacciones](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative.html)
- [Spring Framework, transacciones programáticas (`TransactionTemplate`)](https://docs.spring.io/spring-framework/reference/data-access/transaction/programmatic.html)
- [RFC 9457, Problem Details for HTTP APIs](https://www.rfc-editor.org/rfc/rfc9457)
- [ArchUnit, arquitecturas por capas](https://www.archunit.org/userguide/html/000_Index.html#_layer_checks)
