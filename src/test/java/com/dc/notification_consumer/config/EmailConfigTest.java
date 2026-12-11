package com.dc.notification_consumer.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** Validación de la configuración del email al arrancar (spec notification-email). */
class EmailConfigTest {

    private static final String SECRET = "contraseña-secreta-123";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(EmailConfig.class)
            .withPropertyValues("spring.mail.password=" + SECRET);

    @Test
    void validConfigurationStartsWithResolvedSettings() {
        contextRunner.withPropertyValues(
                        "notification.email.enabled=true",
                        "notification.email.from=avisos@example.com",
                        "notification.email.from-name=Notificaciones Pet",
                        // como llega de NOTIFICATION_EMAIL_TO: separados por comas, con espacios
                        "notification.email.to=uno@example.com, dos@example.com",
                        "notification.email.subject-prefix=[Pet]")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(EmailSettings.class)).isEqualTo(new EmailSettings(
                            "avisos@example.com", "Notificaciones Pet",
                            java.util.List.of("uno@example.com", "dos@example.com"), "[Pet]"));
                });
    }

    @Test
    void withoutFromTheMailUsernameIsTheSender() {
        contextRunner.withPropertyValues(
                        "notification.email.enabled=true",
                        "notification.email.from=",
                        "spring.mail.username=cuenta@example.com",
                        "notification.email.to=uno@example.com")
                .run(context -> assertThat(context.getBean(EmailSettings.class).from())
                        .isEqualTo("cuenta@example.com"));
    }

    @Test
    void aSenderWithDisplayNameKeepsOnlyTheAddressAndUsesTheNameIfNoFromName() {
        contextRunner.withPropertyValues(
                        "notification.email.enabled=true",
                        "notification.email.from=Avisos RB <avisos@example.com>",
                        "notification.email.from-name=",
                        "notification.email.to=uno@example.com")
                .run(context -> {
                    EmailSettings settings = context.getBean(EmailSettings.class);
                    assertThat(settings.from()).isEqualTo("avisos@example.com");
                    assertThat(settings.fromName()).isEqualTo("Avisos RB");
                });
        contextRunner.withPropertyValues(
                        "notification.email.enabled=true",
                        "notification.email.from=Avisos RB <avisos@example.com>",
                        "notification.email.from-name=Notificaciones RB-DC",
                        "notification.email.to=uno@example.com")
                .run(context -> assertThat(context.getBean(EmailSettings.class).fromName())
                        .isEqualTo("Notificaciones RB-DC"));
    }

    @Test
    void failsWithoutRecipientsNamingTheProperty() {
        contextRunner.withPropertyValues(
                        "notification.email.enabled=true",
                        "notification.email.from=avisos@example.com",
                        "notification.email.to=")
                .run(context -> assertThat(context).getFailure()
                        .rootCause()
                        .isInstanceOf(InvalidEmailConfigurationException.class)
                        .hasMessageContaining("notification.email.to")
                        .hasMessageContaining("NOTIFICATION_EMAIL_TO")
                        .hasMessageNotContaining(SECRET));
    }

    @Test
    void failsWithAnInvalidRecipientAddress() {
        contextRunner.withPropertyValues(
                        "notification.email.enabled=true",
                        "notification.email.from=avisos@example.com",
                        "notification.email.to=uno@example.com,no-es-un-email")
                .run(context -> assertThat(context).getFailure()
                        .rootCause()
                        .isInstanceOf(InvalidEmailConfigurationException.class)
                        .hasMessageContaining("no válida")
                        .hasMessageContaining("'no-es-un-email'")
                        .hasMessageNotContaining(SECRET));
    }

    @Test
    void failsWithoutSenderNamingBothProperties() {
        contextRunner.withPropertyValues(
                        "notification.email.enabled=true",
                        "notification.email.to=uno@example.com")
                .run(context -> assertThat(context).getFailure()
                        .rootCause()
                        .isInstanceOf(InvalidEmailConfigurationException.class)
                        .hasMessageContaining("notification.email.from")
                        .hasMessageContaining("spring.mail.username")
                        .hasMessageNotContaining(SECRET));
    }

    @Test
    void failsWithAnInvalidSenderAddress() {
        contextRunner.withPropertyValues(
                        "notification.email.enabled=true",
                        "spring.mail.username=usuario-sin-arroba",
                        "notification.email.to=uno@example.com")
                .run(context -> assertThat(context).getFailure()
                        .rootCause()
                        .hasMessageContaining("spring.mail.username")
                        .hasMessageContaining("'usuario-sin-arroba'")
                        .hasMessageNotContaining(SECRET));
    }

    @Test
    void disabledStartsWithoutAnyEmailConfiguration() {
        contextRunner.withPropertyValues("notification.email.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(EmailSettings.class);
                    assertThat(context.getBean(EmailProperties.class).enabled()).isFalse();
                });
    }
}
