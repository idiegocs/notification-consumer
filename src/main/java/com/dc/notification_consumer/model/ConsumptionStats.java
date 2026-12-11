package com.dc.notification_consumer.model;

import java.time.Instant;

/**
 * Estadísticas del exchange y la cola de notificaciones en el instante en que
 * se consultaron.
 */
public record ConsumptionStats(ExchangeStats exchange, QueueStats queue, Instant collectedAt) {
}
