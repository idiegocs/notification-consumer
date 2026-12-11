package com.dc.notification_consumer.management;

/**
 * Estadísticas de un exchange según el broker.
 *
 * @param name           nombre del exchange
 * @param type           tipo (direct, topic...)
 * @param publishedIn    mensajes publicados en el exchange
 * @param publishedOut   mensajes que el exchange ha enrutado a colas
 * @param publishInRate  mensajes publicados por segundo
 * @param publishOutRate mensajes enrutados por segundo
 */
public record ExchangeStats(
        String name,
        String type,
        long publishedIn,
        long publishedOut,
        double publishInRate,
        double publishOutRate
) {
}
