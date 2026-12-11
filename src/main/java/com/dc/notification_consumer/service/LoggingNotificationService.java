package com.dc.notification_consumer.service;

import com.dc.notification_consumer.model.NotificationMessage;
import com.dc.notification_consumer.service.step.LogNotificationStep;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Procesamiento provisional: solo el paso de registro en log. Lo sustituye
 * NotificationSaga (tarea 2.2 de add-notification-saga-email).
 */
@Component
@RequiredArgsConstructor
public class LoggingNotificationService implements NotificationService {

    private final LogNotificationStep logStep;

    @Override
    public Mono<Void> handle(NotificationMessage message) {
        return logStep.execute(message);
    }
}
