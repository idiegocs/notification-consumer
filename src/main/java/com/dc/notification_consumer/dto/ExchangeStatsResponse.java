package com.dc.notification_consumer.dto;

/**
 * Estadísticas del exchange en la respuesta de {@code GET /api/v1/stats}.
 *
 * @param name           nombre del exchange
 * @param type           tipo (direct, topic...)
 * @param publishedIn    mensajes publicados en el exchange
 * @param publishedOut   mensajes enrutados a colas
 * @param publishInRate  mensajes publicados por segundo
 * @param publishOutRate mensajes enrutados por segundo
 */
public record ExchangeStatsResponse(
        String name,
        String type,
        long publishedIn,
        long publishedOut,
        double publishInRate,
        double publishOutRate
) {
}
