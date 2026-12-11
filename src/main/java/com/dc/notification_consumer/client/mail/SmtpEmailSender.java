package com.dc.notification_consumer.client.mail;

import com.dc.notification_consumer.client.EmailSender;
import com.dc.notification_consumer.model.EmailMessage;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

/**
 * Envía los emails por SMTP con el {@link JavaMailSender} que Spring Boot
 * configura a partir de {@code spring.mail.*} (Gmail por defecto). El envío de
 * Jakarta Mail es bloqueante, así que se ejecuta en {@code boundedElastic} y
 * no en los hilos de Reactor; los timeouts {@code mail.smtp.*} acotan cuánto
 * puede tardar. Solo existe con el email activado.
 */
@Component
@ConditionalOnBooleanProperty("notification.email.enabled")
@RequiredArgsConstructor
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;

    @Override
    public Mono<Void> send(EmailMessage email) {
        return Mono.fromCallable(() -> {
                    mailSender.send(toMimeMessage(email));
                    return email;
                })
                .subscribeOn(Schedulers.boundedElastic())
                .then();
    }

    private MimeMessage toMimeMessage(EmailMessage email) throws MessagingException, UnsupportedEncodingException {
        MimeMessage mime = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mime, false, StandardCharsets.UTF_8.name());
        if (email.fromName().isEmpty()) {
            helper.setFrom(email.from());
        } else {
            helper.setFrom(email.from(), email.fromName());
        }
        helper.setTo(email.to().toArray(String[]::new));
        helper.setSubject(email.subject());
        helper.setText(email.body(), false);
        for (var header : email.headers().entrySet()) {
            mime.setHeader(header.getKey(), header.getValue());
        }
        return mime;
    }
}
