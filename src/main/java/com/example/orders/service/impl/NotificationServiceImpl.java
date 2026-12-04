package com.example.orders.service.impl;

import com.example.orders.model.Order;
import com.example.orders.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Capa: service (la implementación).
 *
 * <p>Simula un email escribiendo en {@code logs/orders.log}. Para enviar correos de verdad se
 * cambia esta clase por una que use {@code JavaMailSender}; nadie más se entera.</p>
 */
@Service
public class NotificationServiceImpl implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationServiceImpl.class);

    @Override
    public void notifyOrderConfirmed(Order order) {
        log.info("[NOTIFICACION] Para el cliente {}: tu orden {} fue CONFIRMADA. Total: {}",
                order.customerId(), order.id(), order.total());
    }

    @Override
    public void notifyOrderCancelled(Order order) {
        log.info("[NOTIFICACION] Para el cliente {}: tu orden {} fue CANCELADA.",
                order.customerId(), order.id());
    }
}
