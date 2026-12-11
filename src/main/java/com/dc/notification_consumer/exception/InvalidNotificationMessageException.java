package com.dc.notification_consumer.exception;

/**
 * El cuerpo de un mensaje no tiene el formato de notificación esperado.
 */
public class InvalidNotificationMessageException extends RuntimeException {

    public InvalidNotificationMessageException(String message, Throwable cause) {
        super(message, cause);
    }
}
