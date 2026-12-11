package com.dc.notification_consumer.dto;

/**
 * Estadísticas de la cola en la respuesta de {@code GET /api/v1/stats}.
 *
 * @param name                   nombre de la cola
 * @param messages               mensajes en la cola (listos + sin confirmar)
 * @param messagesReady          mensajes listos para entregar
 * @param messagesUnacknowledged mensajes entregados pendientes de confirmación
 * @param consumers              consumidores conectados
 * @param delivered              mensajes entregados
 * @param acknowledged           mensajes confirmados
 * @param redelivered            mensajes entregados más de una vez
 * @param deliverRate            entregas por segundo
 * @param ackRate                confirmaciones por segundo
 */
public record QueueStatsResponse(
        String name,
        long messages,
        long messagesReady,
        long messagesUnacknowledged,
        int consumers,
        long delivered,
        long acknowledged,
        long redelivered,
        double deliverRate,
        double ackRate
) {
}
