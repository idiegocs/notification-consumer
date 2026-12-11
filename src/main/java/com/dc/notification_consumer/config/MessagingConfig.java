package com.dc.notification_consumer.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registra {@link MessagingProperties} ({@code notification.messaging.*}): el
 * exchange, la cola y la routing key que usan el consumidor y las estadísticas.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MessagingProperties.class)
public class MessagingConfig {
}
