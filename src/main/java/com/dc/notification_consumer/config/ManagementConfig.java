package com.dc.notification_consumer.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registra {@link ManagementProperties} ({@code notification.management.*}),
 * la configuración de la API de management que usa el cliente de estadísticas.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ManagementProperties.class)
public class ManagementConfig {
}
