package com.dc.notification_consumer.management;

/**
 * Estadísticas de una cola según el broker.
 *
 * @param name                   nombre de la cola
 * @param messages               mensajes en la cola (listos + sin confirmar)
 * @param messagesReady          mensajes listos para entregar
 * @param messagesUnacknowledged mensajes entregados pendientes de confirmación
 * @param consumers              consumidores conectados
 * @param delivered              mensajes entregados (push y basic.get)
 * @param acknowledged           mensajes confirmados por los consumidores
 * @param redelivered            mensajes entregados más de una vez
 * @param deliverRate            entregas por segundo
 * @param ackRate                confirmaciones por segundo
 */
public record QueueStats(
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
