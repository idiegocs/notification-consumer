package com.dc.notification_consumer.mapper;

import com.dc.notification_consumer.config.EmailSettings;
import com.dc.notification_consumer.logging.RequestIdContext;
import com.dc.notification_consumer.model.EmailMessage;
import com.dc.notification_consumer.model.NotificationMessage;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/**
 * Construye el email de aviso de una notificación: asunto con el prefijo y la
 * descripción, cuerpo de texto con el id, la descripción y el detalle como
 * JSON indentado, y la cabecera {@code X-Notification-Id} para que quien lo
 * reciba pueda filtrar o detectar duplicados (solo si el id es seguro, ver
 * {@link NotificationMessage#safeId()}).
 */
public class NotificationEmailMapper {

    public static final String NOTIFICATION_ID_HEADER = "X-Notification-Id";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final EmailSettings settings;

    public NotificationEmailMapper(EmailSettings settings) {
        this.settings = settings;
    }

    public EmailMessage toEmail(NotificationMessage message) {
        String description = textOr(message.description(), "(sin descripción)");
        String subject = settings.subjectPrefix().isEmpty()
                ? description
                : settings.subjectPrefix() + " " + description;
        String detail = message.detail() == null || message.detail().isNull()
                ? "(sin detalle)"
                : JSON.writerWithDefaultPrettyPrinter().writeValueAsString(message.detail())
                        // el pretty printer usa el separador del sistema (\r\n en Windows)
                        .replace("\r\n", "\n");
        String body = """
                Se ha recibido una notificación.

                ID: %s
                Descripción: %s

                Detalle:
                %s
                """.formatted(textOr(message.id(), "(sin id)"), description, detail);
        // Solo un id seguro: uno con saltos de línea añadiría cabeceras al email
        Map<String, String> headers = RequestIdContext.isValid(message.id())
                ? Map.of(NOTIFICATION_ID_HEADER, message.id())
                : Map.of();
        return new EmailMessage(settings.from(), settings.fromName(), settings.to(), subject, body, headers);
    }

    private static String textOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
