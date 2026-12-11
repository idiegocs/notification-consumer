package com.dc.notification_consumer.messaging;

import com.dc.notification_consumer.exception.InvalidNotificationMessageException;
import com.dc.notification_consumer.model.NotificationMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cuerpo JSON en UTF-8 como el que publica pet: {@code {id, description, detail}}.
 * Los campos desconocidos se ignoran; un cuerpo vacío o {@code null} es inválido.
 */
@Component
@RequiredArgsConstructor
public class JsonNotificationMessageConverter implements NotificationMessageConverter {

    private final JsonMapper jsonMapper;

    @Override
    public NotificationMessage convert(byte[] body) {
        NotificationMessage message;
        try {
            message = jsonMapper.readValue(body, NotificationMessage.class);
        } catch (JacksonException ex) {
            throw new InvalidNotificationMessageException(
                    "El cuerpo del mensaje no es una notificación JSON válida: " + ex.getOriginalMessage(), ex);
        }
        if (message == null) {
            throw new InvalidNotificationMessageException(
                    "El cuerpo del mensaje no es una notificación JSON válida: está vacío o es null", null);
        }
        return message;
    }
}
