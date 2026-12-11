package com.dc.notification_consumer.service.step;

import com.dc.notification_consumer.model.NotificationMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Primer paso: registra la notificación en el log (INFO), con el detalle como
 * JSON compacto.
 */
@Slf4j
@Component
@Order(LogNotificationStep.ORDER)
public class LogNotificationStep implements NotificationStep {

    public static final int ORDER = 100;

    @Override
    public String name() {
        return "log";
    }

    @Override
    public Mono<Void> execute(NotificationMessage message) {
        return Mono.fromRunnable(() -> log.info("Notificación recibida id={} description={} detail={}",
                message.id(), message.description(), message.detail()));
    }
}
