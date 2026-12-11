package com.dc.notification_consumer.messaging;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Origen de los mensajes de notificación ({@code notification.messaging.*}).
 * Los valores por defecto están en application.yaml y coinciden con los del
 * productor (pet).
 *
 * @param exchange   exchange direct en el que publica el productor
 * @param queue      cola de la que se consumen los mensajes
 * @param routingKey routing key que enlaza la cola con el exchange
 */
@Validated
@ConfigurationProperties("notification.messaging")
public record MessagingProperties(
        @NotBlank String exchange,
        @NotBlank String queue,
        @NotBlank String routingKey
) {
}
