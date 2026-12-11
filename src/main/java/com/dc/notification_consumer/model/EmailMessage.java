package com.dc.notification_consumer.model;

import java.util.List;
import java.util.Map;

/**
 * Email de texto listo para enviar, independiente del medio de envío.
 *
 * @param from     dirección del remitente
 * @param fromName nombre visible del remitente (vacío: solo la dirección)
 * @param to       destinatarios; todos reciben el mismo email
 * @param subject  asunto
 * @param body     cuerpo en texto plano
 * @param headers  cabeceras adicionales (por ejemplo, {@code X-Notification-Id})
 */
public record EmailMessage(String from, String fromName, List<String> to, String subject, String body,
                           Map<String, String> headers) {

    public EmailMessage {
        to = List.copyOf(to);
        headers = Map.copyOf(headers);
    }
}
