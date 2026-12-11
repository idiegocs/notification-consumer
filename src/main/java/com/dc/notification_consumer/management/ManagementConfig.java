package com.dc.notification_consumer.management;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registra {@link ManagementProperties}. Está en el puerto y no en el adaptador
 * porque la configuración ({@code notification.management.*}) no depende de
 * cómo se consulte la API.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ManagementProperties.class)
public class ManagementConfig {
}
