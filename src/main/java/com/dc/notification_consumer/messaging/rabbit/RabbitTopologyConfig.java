package com.dc.notification_consumer.messaging.rabbit;

import com.dc.notification_consumer.config.MessagingProperties;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topología de mensajería.
 * <p>
 * El exchange (direct), la cola y el binding se declaran con exactamente la
 * misma definición que el productor (pet): durables y sin argumentos. Así el
 * consumidor puede arrancar antes que pet, y si ya existen se reutilizan; con
 * otra definición el broker rechazaría la declaración (406 PRECONDITION_FAILED).
 * Los declara el {@code AmqpAdmin} autoconfigurado antes de empezar a consumir
 * ({@link ReactiveNotificationConsumer}).
 */
@Configuration(proxyBeanMethods = false)
public class RabbitTopologyConfig {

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
}
