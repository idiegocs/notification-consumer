package com.dc.notification_consumer.messaging.rabbit;

import reactor.rabbitmq.Receiver;

/**
 * Crea un {@link Receiver} de Reactor RabbitMQ nuevo, con su propia conexión.
 * El consumidor pide uno en cada intento de conexión, así que un fallo no
 * deja una conexión rota cacheada para el siguiente intento.
 */
@FunctionalInterface
public interface ReceiverFactory {

    Receiver create();
}
