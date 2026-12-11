package com.dc.notification_consumer.monitoring;

import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Publica en /actuator/info solo la versión de Java ({@code java.version}).
 * Sustituye al contribuidor de Spring Boot ({@code management.info.java}),
 * que añade jvm, vendor y runtime: lo relevante de info es la versión del
 * componente ({@code build.version}).
 */
@Component
public class JavaVersionInfoContributor implements InfoContributor {

    @Override
    public void contribute(Info.Builder builder) {
        builder.withDetail("java", Map.of("version", System.getProperty("java.version")));
    }
}
