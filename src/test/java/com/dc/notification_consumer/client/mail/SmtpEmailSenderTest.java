package com.dc.notification_consumer.client.mail;

import com.dc.notification_consumer.model.EmailMessage;
import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.Address;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Envío SMTP contra GreenMail, un servidor de correo en memoria: no hace
 * falta Docker y nunca sale un email real.
 */
class SmtpEmailSenderTest {

    @RegisterExtension
    static final GreenMailExtension GREEN_MAIL = new GreenMailExtension(ServerSetupTest.SMTP.dynamicPort());

    /** Servidor que exige autenticación con un usuario concreto, como Gmail. */
    @RegisterExtension
    static final GreenMailExtension AUTH_GREEN_MAIL = new GreenMailExtension(ServerSetupTest.SMTP.dynamicPort())
            .withConfiguration(GreenMailConfiguration.aConfig()
                    .withUser("cuenta@example.com", "cuenta@example.com", "correcta"));

    private static final EmailMessage EMAIL = new EmailMessage("avisos@example.com", "Notificaciones Pet",
            List.of("a@example.com", "b@example.com"), "[Pet] Alta de mascota",
            "Se ha recibido una notificación.\n\nDescripción: Alta de mascota con acentos: áéíóú ñ\n",
            Map.of("X-Notification-Id", "a1"));

    private static JavaMailSenderImpl mailSenderOnPort(int port) {
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost("127.0.0.1");
        mailSender.setPort(port);
        Properties properties = new Properties();
        properties.put("mail.smtp.connectiontimeout", "2000");
        properties.put("mail.smtp.timeout", "2000");
        mailSender.setJavaMailProperties(properties);
        return mailSender;
    }

    @Test
    void deliversOneEmailToAllRecipientsWithSenderSubjectBodyAndHeader() throws Exception {
        SmtpEmailSender sender = new SmtpEmailSender(mailSenderOnPort(GREEN_MAIL.getSmtp().getPort()));

        StepVerifier.create(sender.send(EMAIL)).verifyComplete();

        MimeMessage[] received = GREEN_MAIL.getReceivedMessages();
        // un email por destinatario en GreenMail, pero un único envío con los dos en To
        assertThat(received).hasSize(2);
        MimeMessage message = received[0];
        InternetAddress from = (InternetAddress) message.getFrom()[0];
        assertThat(from.getAddress()).isEqualTo("avisos@example.com");
        assertThat(from.getPersonal()).isEqualTo("Notificaciones Pet");
        assertThat(message.getAllRecipients()).extracting(Address::toString)
                .containsExactly("a@example.com", "b@example.com");
        assertThat(message.getSubject()).isEqualTo("[Pet] Alta de mascota");
        assertThat(message.getContentType()).containsIgnoringCase("text/plain").containsIgnoringCase("UTF-8");
        assertThat((String) message.getContent()).contains("áéíóú ñ");
        assertThat(message.getHeader("X-Notification-Id")).containsExactly("a1");
        assertThat(GreenMailUtil.getBody(message)).isNotBlank();
    }

    @Test
    void withoutFromNameTheSenderIsOnlyTheAddress() throws Exception {
        SmtpEmailSender sender = new SmtpEmailSender(mailSenderOnPort(GREEN_MAIL.getSmtp().getPort()));
        EmailMessage email = new EmailMessage("avisos@example.com", "", List.of("a@example.com"),
                "Asunto", "Cuerpo", Map.of());

        StepVerifier.create(sender.send(email)).verifyComplete();

        assertThat(GREEN_MAIL.getReceivedMessages()[0].getFrom()[0].toString()).isEqualTo("avisos@example.com");
    }

    @Test
    void failsWhenTheServerRejectsTheCredentials() {
        JavaMailSenderImpl mailSender = mailSenderOnPort(AUTH_GREEN_MAIL.getSmtp().getPort());
        mailSender.setUsername("cuenta@example.com");
        mailSender.setPassword("incorrecta");
        mailSender.getJavaMailProperties().put("mail.smtp.auth", "true");

        StepVerifier.create(new SmtpEmailSender(mailSender).send(EMAIL))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOf(MailAuthenticationException.class)
                        .hasMessageNotContaining("incorrecta"))
                .verify();
        assertThat(AUTH_GREEN_MAIL.getReceivedMessages()).isEmpty();
    }

    @Test
    void sendsWhenTheServerAcceptsTheCredentials() {
        JavaMailSenderImpl mailSender = mailSenderOnPort(AUTH_GREEN_MAIL.getSmtp().getPort());
        mailSender.setUsername("cuenta@example.com");
        mailSender.setPassword("correcta");
        mailSender.getJavaMailProperties().put("mail.smtp.auth", "true");

        StepVerifier.create(new SmtpEmailSender(mailSender).send(EMAIL)).verifyComplete();
        assertThat(AUTH_GREEN_MAIL.getReceivedMessages()).hasSize(2);
    }

    @Test
    void failsWhenTheServerIsNotReachable() {
        // puerto 1: no hay nada escuchando
        SmtpEmailSender sender = new SmtpEmailSender(mailSenderOnPort(1));

        StepVerifier.create(sender.send(EMAIL))
                .expectError(MailException.class)
                .verify();
    }

    @Test
    void doesNothingUntilSubscribed() {
        SmtpEmailSender sender = new SmtpEmailSender(mailSenderOnPort(GREEN_MAIL.getSmtp().getPort()));

        sender.send(EMAIL);

        assertThat(GREEN_MAIL.getReceivedMessages()).isEmpty();
    }
}
