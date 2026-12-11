package com.dc.notification_consumer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Paso de email de cada notificación ({@code notification.email.*}). Los
 * valores llegan por variables de entorno ({@code NOTIFICATION_EMAIL_*}, ver
 * application.yaml); el servidor SMTP se configura aparte en
 * {@code spring.mail.*}. Con el email activado, {@link EmailConfig} comprueba
 * al arrancar que la configuración está completa.
 *
 * @param enabled       si se envía un email por notificación
 * @param from          dirección del remitente; vacía, se usa {@code spring.mail.username}
 * @param fromName      nombre visible del remitente
 * @param to            destinatarios (en la variable de entorno, separados por comas)
 * @param subjectPrefix texto delante de la descripción en el asunto
 */
@ConfigurationProperties("notification.email")
public record EmailProperties(
        @DefaultValue("true") boolean enabled,
        String from,
        String fromName,
        @DefaultValue List<String> to,
        String subjectPrefix
) {
}
