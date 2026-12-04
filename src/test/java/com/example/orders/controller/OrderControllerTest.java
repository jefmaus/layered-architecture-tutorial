package com.example.orders.controller;

import com.example.orders.dto.OrderItemResponse;
import com.example.orders.dto.OrderResponse;
import com.example.orders.exception.BusinessException;
import com.example.orders.exception.ConcurrentOrderModificationException;
import com.example.orders.exception.InvalidOrderStateException;
import com.example.orders.exception.OrderNotFoundException;
import com.example.orders.service.OrderService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test de la capa controller: solo se levanta Spring MVC y el service es un mock.
 * Comprueba la traducción HTTP ⇄ service y que cada excepción acabe en su código HTTP.
 */
@WebMvcTest(OrderController.class)
class OrderControllerTest {

    private static final UUID ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String VALID = """
            { "customerId": "customer-1",
              "items": [ { "productId": "SKU-1", "productName": "Teclado", "quantity": 2, "unitPrice": 10.00 } ] }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    private static OrderResponse response(String status) {
        return new OrderResponse(ID.toString(), "customer-1", status,
                List.of(new OrderItemResponse("SKU-1", "Teclado", 2, new BigDecimal("10.00"), new BigDecimal("20.00"))),
                new BigDecimal("20.00"), Instant.parse("2026-01-01T10:00:00Z"));
    }

    @Test
    @DisplayName("POST /api/orders → 201, cabecera Location y el JSON del service")
    void create() throws Exception {
        given(orderService.createOrder(any())).willReturn(response("PENDING"));

        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/orders/" + ID)))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.items[0].subtotal").value(20.0))
                .andExpect(jsonPath("$.total").value(20.0));
    }

    @Test
    @DisplayName("Faltan campos → 400 con un error por campo, y el service ni se entera")
    void missingFields() throws Exception {
        String invalid = """
                { "customerId": "", "items": [ { "productName": "Teclado", "unitPrice": 5 } ] }
                """;

        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Petición inválida"))
                .andExpect(jsonPath("$.errors.customerId").value("es obligatorio"))
                .andExpect(jsonPath("$['errors']['items[0].productId']").value("es obligatorio"))
                .andExpect(jsonPath("$['errors']['items[0].quantity']").value("es obligatorio"));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("JSON roto → 400 con un mensaje en español")
    void brokenJson() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{ esto no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El cuerpo no es un JSON válido"));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("Un id que no es UUID → 400")
    void badId() throws Exception {
        mockMvc.perform(post("/api/orders/abc/confirm"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.id").value("no es un identificador válido"));

        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("GET /api/orders → 200 con la lista")
    void list() throws Exception {
        given(orderService.getAllOrders()).willReturn(List.of(response("PENDING"), response("CONFIRMED")));

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].status").value("CONFIRMED"));
    }

    @Test
    @DisplayName("OrderNotFoundException → 404")
    void notFound() throws Exception {
        given(orderService.getOrder(ID)).willThrow(new OrderNotFoundException(ID));

        mockMvc.perform(get("/api/orders/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Orden no encontrada"))
                .andExpect(jsonPath("$.orderId").value(ID.toString()));
    }

    @Test
    @DisplayName("InvalidOrderStateException → 409 con el estado actual y el pedido")
    void conflict() throws Exception {
        given(orderService.confirmOrder(ID)).willThrow(new InvalidOrderStateException(ID, "CANCELLED", "CONFIRMED"));

        mockMvc.perform(post("/api/orders/{id}/confirm", ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.currentStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.targetStatus").value("CONFIRMED"));
    }

    @Test
    @DisplayName("Otra petición cambió la orden a la vez (@Version) → 409")
    void concurrentChange() throws Exception {
        given(orderService.cancelOrder(ID)).willThrow(new ConcurrentOrderModificationException(ID, null));

        mockMvc.perform(post("/api/orders/{id}/cancel", ID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("La orden cambió mientras se procesaba"));
    }

    @Test
    @DisplayName("BusinessException → 422")
    void businessRule() throws Exception {
        given(orderService.createOrder(any())).willThrow(new BusinessException("La orden debe tener al menos una línea"));

        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Regla de negocio violada"))
                .andExpect(jsonPath("$.detail").value("La orden debe tener al menos una línea"));
    }

    @Test
    @DisplayName("Error inesperado → 500 sin mostrar el mensaje interno")
    void unexpected() throws Exception {
        given(orderService.getOrder(ID)).willThrow(new IllegalStateException("contraseña de la BD en el mensaje"));

        mockMvc.perform(get("/api/orders/{id}", ID))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Error interno"))
                .andExpect(jsonPath("$.detail").value("Ocurrió un error inesperado"));
    }
}
