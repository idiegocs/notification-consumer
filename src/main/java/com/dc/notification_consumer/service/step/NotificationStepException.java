package com.dc.notification_consumer.service.step;

import lombok.Getter;

/**
 * Un paso del procesamiento de una notificación ha fallado. Identifica el paso
 * y la notificación; la causa original va como {@code cause}.
 */
@Getter
public class NotificationStepException extends RuntimeException {

    private final String stepName;
    private final String notificationId;

    public NotificationStepException(String stepName, String notificationId, Throwable cause) {
        super("Ha fallado el paso '" + stepName + "' de la notificación " + notificationId + ": "
                + cause.getMessage(), cause);
        this.stepName = stepName;
        this.notificationId = notificationId;
    }
}
