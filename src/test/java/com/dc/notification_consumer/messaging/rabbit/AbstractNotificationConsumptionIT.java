package com.dc.notification_consumer.messaging.rabbit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import java.nio.charset.StandardCharsets;

/**
 * Base de los IT de consumo: un RabbitMQ de Testcontainers en el que, antes de
 * arrancar la aplicación, se crea la topología con la misma definición que pet
 * (exchange direct durable, cola durable sin argumentos y binding), y
 * utilidades para publicar mensajes como los publica pet.
 * <p>
 * Cada clase cierra su contexto al terminar para que su consumidor no compita
 * por los mensajes con el de otra clase.
 */
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
abstract class AbstractNotificationConsumptionIT {

    static final String EXCHANGE = "notify.exchange";
    static final String QUEUE = "notify.messages";
    static final String ROUTING_KEY = "notify.message";

    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4-management");

    private static CachingConnectionFactory petConnectionFactory;
    static RabbitTemplate pet;
    static RabbitAdmin petAdmin;

    @BeforeAll
    static void createTopologyLikePet() {
        RABBIT.start();
        petConnectionFactory = new CachingConnectionFactory(RABBIT.getHost(), RABBIT.getAmqpPort());
        petConnectionFactory.setUsername(RABBIT.getAdminUsername());
        petConnectionFactory.setPassword(RABBIT.getAdminPassword());
        petAdmin = new RabbitAdmin(petConnectionFactory);
        DirectExchange exchange = new DirectExchange(EXCHANGE, true, false);
        Queue queue = new Queue(QUEUE, true, false, false);
        Binding binding = BindingBuilder.bind(queue).to(exchange).with(ROUTING_KEY);
        petAdmin.declareExchange(exchange);
        petAdmin.declareQueue(queue);
        petAdmin.declareBinding(binding);
        pet = new RabbitTemplate(petConnectionFactory);
    }

    @AfterAll
    static void closePetConnection() {
        petConnectionFactory.destroy();
    }

    /** Publica como pet: JSON UTF-8, persistente, message-id = id y sin __TypeId__. */
    static void publishLikePet(String id, String json) {
        publish(id, json);
    }

    static void publish(String messageId, String body) {
        Message message = MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding("UTF-8")
                .setMessageId(messageId)
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
        pet.send(EXCHANGE, ROUTING_KEY, message);
    }

    static String petMessage(String id) {
        return "{\"id\":\"" + id + "\",\"description\":\"Alta de mascota\",\"detail\":{\"petId\":7}}";
    }
}
