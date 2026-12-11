package com.dc.notification_consumer.management;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

/**
 * Acceso a la API HTTP de RabbitMQ Management ({@code notification.management.*}),
 * de la que salen las estadísticas de consumo. Los valores por defecto están en
 * application.yaml.
 *
 * @param url      URL base de la API, p. ej. {@code http://localhost:15672}
 * @param username usuario con permiso de lectura de la API (tag monitoring o administrator)
 * @param password contraseña del usuario
 */
@Validated
@ConfigurationProperties("notification.management")
public record ManagementProperties(
        @NotNull URI url,
        @NotBlank String username,
        @NotBlank String password
) {

    /** Sin la contraseña: estas propiedades pueden acabar en un log. */
    @Override
    public String toString() {
        return "ManagementProperties[url=" + url + ", username=" + username + "]";
    }
}
