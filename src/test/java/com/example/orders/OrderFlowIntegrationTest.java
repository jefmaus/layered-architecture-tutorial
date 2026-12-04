package com.example.orders;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * De punta a punta, con todas las capas de verdad:
 * HTTP → OrderController → OrderService → Order (model) → OrderRepository → H2, y vuelta.
 */
@SpringBootTest(properties = "app.demo-data.enabled=false")
@AutoConfigureMockMvc
class OrderFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Crear → consultar → confirmar → confirmar otra vez (409) → cancelar → listar")
    void lifecycle() throws Exception {
        String body = mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        { "customerId": "customer-42",
                          "items": [
                            { "productId": "SKU-1", "productName": "Teclado", "quantity": 2, "unitPrice": 10.00 },
                            { "productId": "SKU-2", "productName": "Monitor", "quantity": 1, "unitPrice": 150.50 } ] }
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");

        mockMvc.perform(get("/api/orders/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.total").value(170.5));

        mockMvc.perform(post("/api/orders/{id}/confirm", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(post("/api/orders/{id}/confirm", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.currentStatus").value("CONFIRMED"));

        mockMvc.perform(post("/api/orders/{id}/cancel", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(id)));
    }

    @Test
    @DisplayName("Una orden que no existe → 404")
    void unknown() throws Exception {
        mockMvc.perform(get("/api/orders/{id}", "00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Una orden sin líneas pasa el DTO pero la rechaza el model → 422")
    void emptyOrder() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"customerId\": \"customer-1\", \"items\": [] }"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La orden debe tener al menos una línea"));
    }
}
