package com.dc.notification_consumer;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * Apunta notification.management.* a la API de management del RabbitMQ de
 * Testcontainers (puerto aleatorio y credenciales del contenedor), para los
 * tests de integración que consultan estadísticas.
 */
@TestConfiguration(proxyBeanMethods = false)
@Import(TestcontainersConfiguration.class)
public class ManagementApiTestConfiguration {

    @Bean
    DynamicPropertyRegistrar managementApiProperties(RabbitMQContainer rabbitMqContainer) {
        return registry -> {
            registry.add("notification.management.url", rabbitMqContainer::getHttpUrl);
            registry.add("notification.management.username", rabbitMqContainer::getAdminUsername);
            registry.add("notification.management.password", rabbitMqContainer::getAdminPassword);
        };
    }
}
