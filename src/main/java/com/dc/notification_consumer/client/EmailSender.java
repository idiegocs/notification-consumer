package com.dc.notification_consumer.client;

import com.dc.notification_consumer.model.EmailMessage;
import reactor.core.publisher.Mono;

/**
 * Envía emails. El {@code Mono} completa cuando el servidor de correo ha
 * aceptado el email y termina con error si no se ha podido enviar; no
 * reintenta (los reintentos son cosa de quien lo usa).
 */
public interface EmailSender {

    Mono<Void> send(EmailMessage email);
}
