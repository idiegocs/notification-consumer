package com.dc.notification_consumer.config;

import java.util.List;

/**
 * Configuración del email ya validada y resuelta, la que usa el paso de email.
 * Solo existe como bean con el email activado.
 *
 * @param from          dirección efectiva del remitente
 * @param fromName      nombre visible del remitente (puede estar vacío)
 * @param to            destinatarios, al menos uno
 * @param subjectPrefix prefijo del asunto (puede estar vacío)
 */
public record EmailSettings(String from, String fromName, List<String> to, String subjectPrefix) {

    public EmailSettings {
        to = List.copyOf(to);
    }
}
