package com.dc.notification_consumer.messaging;

import com.dc.notification_consumer.exception.InvalidNotificationMessageException;
import com.dc.notification_consumer.model.NotificationMessage;

/**
 * Convierte el cuerpo de un mensaje recibido en una {@link NotificationMessage}.
 */
public interface NotificationMessageConverter {

    /**
     * @throws InvalidNotificationMessageException si el cuerpo no tiene el formato esperado
     */
    NotificationMessage convert(byte[] body);
}
