package com.dc.notification_consumer.messaging.rabbit;

import com.dc.notification_consumer.messaging.MessagingProperties;
import com.rabbitmq.client.ConnectionFactory;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitConnectionDetails;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.scheduler.Schedulers;
import reactor.rabbitmq.RabbitFlux;
import reactor.rabbitmq.ReceiverOptions;

import java.time.Duration;

/**
 * Topología de mensajería y conexión del consumidor reactivo.
 * <p>
 * El exchange (direct), la cola y el binding se declaran con exactamente la
 * misma definición que el productor (pet): durables y sin argumentos. Así el
 * consumidor puede arrancar antes que pet, y si ya existen se reutilizan; con
 * otra definición el broker rechazaría la declaración (406 PRECONDITION_FAILED).
 * Los declara el {@code RabbitAdmin} autoconfigurado antes de empezar a
 * consumir ({@link ReactiveNotificationConsumer}).
 */
@Configuration(proxyBeanMethods = false)
public class RabbitMessagingConfig {

    @Bean
    DirectExchange messagingExchange(MessagingProperties properties) {
        return ExchangeBuilder.directExchange(properties.exchange()).durable(true).build();
    }

    @Bean
    Queue messagingQueue(MessagingProperties properties) {
        return QueueBuilder.durable(properties.queue()).build();
    }

    @Bean
    Binding messagingBinding(Queue messagingQueue, DirectExchange messagingExchange, MessagingProperties properties) {
        return BindingBuilder.bind(messagingQueue).to(messagingExchange).with(properties.routingKey());
    }

    /**
     * Receivers de Reactor RabbitMQ conectados al mismo broker que Spring
     * ({@code spring.rabbitmq.*}, o el de Testcontainers con @ServiceConnection),
     * con el timeout de conexión configurado y recuperación automática.
     */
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
