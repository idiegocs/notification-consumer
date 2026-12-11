package com.dc.notification_consumer.messaging;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registra {@link MessagingProperties}. Está fuera del adaptador de RabbitMQ
 * porque la configuración ({@code notification.messaging.*}) es del puerto:
 * cambiar de broker no debe hacerla desaparecer.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MessagingProperties.class)
public class MessagingConfig {
}
