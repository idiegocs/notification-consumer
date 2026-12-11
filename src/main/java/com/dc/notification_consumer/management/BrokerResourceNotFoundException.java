package com.dc.notification_consumer.management;

import lombok.Getter;

/**
 * El exchange o la cola no existen en el broker. El mensaje se puede mostrar
 * al cliente: solo contiene el tipo y el nombre del recurso.
 */
@Getter
public class BrokerResourceNotFoundException extends RuntimeException {

    private final String name;

    private BrokerResourceNotFoundException(String description, String name) {
        super("No existe " + description + " '" + name + "' en el broker");
        this.name = name;
    }

    public static BrokerResourceNotFoundException exchange(String name) {
        return new BrokerResourceNotFoundException("el exchange", name);
    }

    public static BrokerResourceNotFoundException queue(String name) {
        return new BrokerResourceNotFoundException("la cola", name);
    }
}
