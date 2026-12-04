package com.example.orders.service;

import com.example.orders.model.Order;

/**
 * Capa: service (la interfaz).
 *
 * <p>Avisar al cliente de que su orden cambió. Hoy la implementación escribe en el log
 * ({@code NotificationServiceImpl}); para enviar emails se escribe otra implementación y
 * {@code OrderService} no cambia.</p>
 */
public interface NotificationService {

    void notifyOrderConfirmed(Order order);

    void notifyOrderCancelled(Order order);
}
