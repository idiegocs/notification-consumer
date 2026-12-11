package com.dc.notification_consumer.service.step;

import com.dc.notification_consumer.model.NotificationMessage;
import reactor.core.publisher.Mono;

/**
 * Un paso del procesamiento de una notificación (saga). Los pasos se ejecutan
 * en el orden de su {@code @Order}, uno detrás de otro, y el mensaje solo se
 * confirma al broker cuando terminan todos. Añadir un paso es crear un
 * {@code @Component} que implemente esta interfaz.
 */
public interface NotificationStep {

    /** Nombre corto del paso para el log (por ejemplo, {@code log} o {@code email}). */
    String name();

    /** Ejecuta el paso; un error hace fallar el procesamiento del mensaje. */
    Mono<Void> execute(NotificationMessage message);
}
