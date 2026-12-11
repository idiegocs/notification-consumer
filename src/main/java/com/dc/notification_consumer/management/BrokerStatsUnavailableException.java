package com.dc.notification_consumer.management;

/**
 * No se han podido obtener las estadísticas del broker: la API no responde a
 * tiempo, no es accesible, rechaza las credenciales o falla. El mensaje es
 * para el log; no debe mostrarse al cliente porque puede incluir la URL del
 * broker.
 */
public class BrokerStatsUnavailableException extends RuntimeException {

    public BrokerStatsUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public BrokerStatsUnavailableException(String message) {
        super(message);
    }
}
