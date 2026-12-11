package com.dc.notification_consumer.config;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.List;

/**
 * Registra {@link EmailProperties} y, con el email activado, comprueba al
 * arrancar que la configuración está completa y publica la configuración
 * resuelta ({@link EmailSettings}). Si falta algo, la aplicación no arranca y
 * el error dice qué propiedad corregir.
 * <p>
 * Las direcciones se validan con {@link InternetAddress}, la misma clase que
 * usa el envío, para que una dirección que pasa la validación también se pueda
 * enviar.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EmailProperties.class)
public class EmailConfig {

    static final String MAIL_USERNAME = "spring.mail.username";

    @Bean
    @ConditionalOnBooleanProperty("notification.email.enabled")
    EmailSettings emailSettings(EmailProperties properties, Environment environment) {
        return validate(properties, environment.getProperty(MAIL_USERNAME, ""));
    }

    static EmailSettings validate(EmailProperties properties, String mailUsername) {
        List<String> to = properties.to().stream().map(String::strip).filter(address -> !address.isEmpty()).toList();
        if (to.isEmpty()) {
            throw new InvalidEmailConfigurationException("El email está activado pero no hay destinatarios: "
                    + "define notification.email.to (variable NOTIFICATION_EMAIL_TO, separados por comas) "
                    + "o desactiva el email con NOTIFICATION_EMAIL_ENABLED=false");
        }
        for (String address : to) {
            requireValidAddress(address, "notification.email.to (NOTIFICATION_EMAIL_TO)");
        }

        String from = isBlank(properties.from()) ? mailUsername.strip() : properties.from().strip();
        if (from.isEmpty()) {
            throw new InvalidEmailConfigurationException("El email está activado pero no hay remitente: "
                    + "define notification.email.from (NOTIFICATION_EMAIL_FROM) o "
                    + MAIL_USERNAME + " (MAIL_USERNAME)");
        }
        InternetAddress sender = requireValidAddress(from, isBlank(properties.from())
                ? MAIL_USERNAME + " (MAIL_USERNAME), usado como remitente"
                : "notification.email.from (NOTIFICATION_EMAIL_FROM)");

        // "Avisos <a@x.com>": la dirección va sola al envío; el nombre, si no hay from-name
        String fromName = isBlank(properties.fromName()) && sender.getPersonal() != null
                ? sender.getPersonal()
                : nullToEmpty(properties.fromName());
        return new EmailSettings(sender.getAddress(), fromName, to, nullToEmpty(properties.subjectPrefix()));
    }

    private static InternetAddress requireValidAddress(String address, String property) {
        try {
            InternetAddress parsed = new InternetAddress(address, true);
            parsed.validate();
            return parsed;
        } catch (AddressException e) {
            throw new InvalidEmailConfigurationException(
                    "Dirección de email no válida en " + property + ": '" + address + "'");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value.strip();
    }
}
