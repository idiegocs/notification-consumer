package com.dc.notification_consumer.messaging.rabbit;

import com.rabbitmq.client.Address;
import com.rabbitmq.client.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.scheduler.Schedulers;
import reactor.rabbitmq.RabbitFlux;
import reactor.rabbitmq.ReceiverOptions;

/**
 * Conexión del consumidor reactivo. Reutiliza la {@link ConnectionFactory} de
 * RabbitMQ que Spring Boot configura a partir de {@code spring.rabbitmq.*} (o
 * de Testcontainers con @ServiceConnection): credenciales, virtual host, SSL,
 * heartbeat y timeouts son los mismos que los de Spring (health, AmqpAdmin).
 * Se conecta a todas las direcciones configuradas, en orden, para tener
 * failover. La reconexión la gestiona el reintento del consumidor.
 */
@Configuration(proxyBeanMethods = false)
public class RabbitReceiverConfig {

    static final String CONNECTION_NAME = "notification-consumer-receiver";

    @Bean
    ReceiverFactory receiverFactory(CachingConnectionFactory springConnectionFactory,
                                    RabbitConnectionDetails connectionDetails) {
        ConnectionFactory connectionFactory = springConnectionFactory.getRabbitConnectionFactory();
        Address[] addresses = addresses(connectionDetails);
        return () -> RabbitFlux.createReceiver(new ReceiverOptions()
                .connectionSupplier(connectionFactory, factory -> factory.newConnection(addresses, CONNECTION_NAME))
                .connectionSubscriptionScheduler(Schedulers.boundedElastic()));
    }

    static Address[] addresses(RabbitConnectionDetails connectionDetails) {
        return connectionDetails.getAddresses().stream()
                .map(address -> new Address(address.host(), address.port()))
                .toArray(Address[]::new);
    }
}
