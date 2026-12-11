package com.dc.notification_consumer.dto;

import java.time.Instant;

/**
 * Respuesta de {@code GET /api/v1/stats}: estadísticas del broker para el
 * exchange y la cola configurados.
 *
 * @param exchange    estadísticas del exchange
 * @param queue       estadísticas de la cola
 * @param collectedAt instante (UTC) en que se obtuvieron
 */
public record ConsumptionStatsResponse(
        ExchangeStatsResponse exchange,
        QueueStatsResponse queue,
        Instant collectedAt
) {
}
