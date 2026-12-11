package com.dc.notification_consumer.messaging.rabbit;

import com.dc.notification_consumer.messaging.MessagingProperties;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Topología de mensajería y conversión de los mensajes recibidos.
 * <p>
 * El exchange (direct), la cola y el binding se declaran con exactamente la
 * misma definición que el productor (pet): durables y sin argumentos. Así el
 * consumidor puede arrancar antes que pet, y si ya existen se reutilizan; con
 * otra definición el broker rechazaría la declaración (406 PRECONDITION_FAILED).
 * El {@code RabbitAdmin} autoconfigurado los crea al abrir la conexión.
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
     * Convierte el cuerpo JSON al tipo del parámetro del listener. El productor
     * no envía la cabecera {@code __TypeId__}, así que el tipo se infiere del
     * método. Spring Boot lo aplica a la factoría de listeners.
     */
    @Bean
    JacksonJsonMessageConverter jsonMessageConverter(JsonMapper jsonMapper) {
        return new JacksonJsonMessageConverter(jsonMapper);
    }
}
