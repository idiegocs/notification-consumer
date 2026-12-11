package com.dc.notification_consumer.service;

import com.dc.notification_consumer.model.NotificationMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Primera implementación: solo registra cada mensaje en el log (INFO), con el
 * detalle como JSON compacto.
 */
@Slf4j
@Component
public class LoggingNotificationService implements NotificationService {

    @Override
    public Mono<Void> handle(NotificationMessage message) {
        return Mono.fromRunnable(() -> log.info("Notificación recibida id={} description={} detail={}",
                message.id(), message.description(), message.detail()));
    }
}
