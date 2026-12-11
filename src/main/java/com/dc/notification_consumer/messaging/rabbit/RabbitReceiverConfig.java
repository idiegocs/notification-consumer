package com.dc.notification_consumer.messaging.rabbit;

import com.rabbitmq.client.ConnectionFactory;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitConnectionDetails;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.scheduler.Schedulers;
import reactor.rabbitmq.RabbitFlux;
import reactor.rabbitmq.ReceiverOptions;

import java.time.Duration;

/**
 * Conexión del consumidor reactivo: receivers de Reactor RabbitMQ conectados
 * al mismo broker que Spring ({@code spring.rabbitmq.*}, o el de
 * Testcontainers con @ServiceConnection), con el timeout de conexión
 * configurado y recuperación automática.
 */
@Configuration(proxyBeanMethods = false)
public class RabbitReceiverConfig {

    @Bean
    ReceiverFactory receiverFactory(RabbitConnectionDetails connectionDetails, RabbitProperties rabbitProperties) {
        ConnectionFactory connectionFactory = new ConnectionFactory();
        RabbitConnectionDetails.Address address = connectionDetails.getFirstAddress();
        connectionFactory.setHost(address.host());
        connectionFactory.setPort(address.port());
        connectionFactory.setUsername(connectionDetails.getUsername());
        connectionFactory.setPassword(connectionDetails.getPassword());
        if (connectionDetails.getVirtualHost() != null) {
            connectionFactory.setVirtualHost(connectionDetails.getVirtualHost());
        }
        Duration timeout = rabbitProperties.getConnectionTimeout();
        if (timeout != null) {
            connectionFactory.setConnectionTimeout((int) timeout.toMillis());
        }
        connectionFactory.setAutomaticRecoveryEnabled(true);
        return () -> RabbitFlux.createReceiver(new ReceiverOptions()
                .connectionFactory(connectionFactory)
                .connectionSubscriptionScheduler(Schedulers.boundedElastic()));
    }
}
