package com.dc.notification_consumer.service;

import com.dc.notification_consumer.model.NotificationMessage;
import reactor.core.publisher.Mono;

/**
 * Procesa los mensajes de notificación recibidos.
 * <p>
 * Es el punto de entrada de la lógica de negocio: no conoce el broker, así que
 * cambiar qué se hace con un mensaje es cambiar la implementación, sin tocar
 * el consumidor.
 */
public interface NotificationService {

    /**
     * Procesa el mensaje. El consumidor lo confirma al broker cuando el
     * {@code Mono} completa; si termina con error, se reencola.
     */
    Mono<Void> handle(NotificationMessage message);
}
