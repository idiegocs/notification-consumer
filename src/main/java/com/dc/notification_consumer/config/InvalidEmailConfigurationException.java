package com.dc.notification_consumer.config;

/**
 * La configuración del email está incompleta o tiene direcciones no válidas.
 * El mensaje nombra la propiedad y la variable de entorno que hay que
 * corregir; nunca incluye la contraseña del servidor de correo.
 */
public class InvalidEmailConfigurationException extends RuntimeException {

    public InvalidEmailConfigurationException(String message) {
        super(message);
    }
}
