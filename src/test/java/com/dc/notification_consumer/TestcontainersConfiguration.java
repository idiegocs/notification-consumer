package com.dc.notification_consumer;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * RabbitMQ desechable para los tests de integración (*IT), con la misma imagen que
 * el contenedor de desarrollo (incluye el plugin de management). Spring Boot
 * configura la conexión AMQP a partir de él gracias a @ServiceConnection.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbitMqContainer() {
        return new RabbitMQContainer("rabbitmq:4-management");
    }
}
