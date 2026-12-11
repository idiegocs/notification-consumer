package com.dc.notification_consumer.service.step;

import com.dc.notification_consumer.client.EmailSender;
import com.dc.notification_consumer.config.EmailSettings;
import com.dc.notification_consumer.mapper.NotificationEmailMapper;
import com.dc.notification_consumer.model.EmailMessage;
import com.dc.notification_consumer.model.NotificationMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;

/**
 * Segundo paso: avisa por email de la notificación a los destinatarios
 * configurados. Solo existe con el email activado
 * ({@code notification.email.enabled}).
 * <p>
 * Un fallo puntual del servidor de correo se reintenta aquí, hasta
 * {@value #MAX_RETRIES} veces con espera creciente, y cada intento tiene un
 * límite de 15 s; si sigue fallando, el paso
 * falla y el mensaje sigue la política del consumidor (reencolar una vez).
 * El log indica a cuántos destinatarios se envió, no sus direcciones.
 */
@Slf4j
@Component
@Order(EmailNotificationStep.ORDER)
@ConditionalOnBooleanProperty("notification.email.enabled")
public class EmailNotificationStep implements NotificationStep {

    public static final int ORDER = 200;
    static final int MAX_RETRIES = 2;
    static final Duration FIRST_BACKOFF = Duration.ofSeconds(1);
    static final Duration MAX_BACKOFF = Duration.ofSeconds(5);
    /**
     * Límite de un intento completo. Los timeouts {@code mail.smtp.*} limitan
     * cada operación con el servidor, no el intento: un SMTP que responde justo
     * antes de cada timeout podría alargar un intento sin límite.
     */
    static final Duration ATTEMPT_TIMEOUT = Duration.ofSeconds(15);

    private final EmailSender emailSender;
    private final NotificationEmailMapper mapper;

    public EmailNotificationStep(EmailSender emailSender, EmailSettings settings) {
        this.emailSender = emailSender;
        this.mapper = new NotificationEmailMapper(settings);
    }

    @Override
    public String name() {
        return "email";
    }

    @Override
    public Mono<Void> execute(NotificationMessage message) {
        return Mono.defer(() -> {
            EmailMessage email = mapper.toEmail(message);
            return emailSender.send(email)
                    .timeout(ATTEMPT_TIMEOUT)
                    .retryWhen(Retry.backoff(MAX_RETRIES, FIRST_BACKOFF)
                            .maxBackoff(MAX_BACKOFF)
                            .doBeforeRetry(signal -> log.warn(
                                    "Error al enviar el email de la notificación {} (intento {} de {}): {}; se reintenta",
                                    message.safeId(), signal.totalRetries() + 1, MAX_RETRIES + 1,
                                    signal.failure().getMessage()))
                            // tras el último intento, el error original y no RetryExhaustedException
                            .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                    .doOnSuccess(done -> log.info("Email de la notificación {} enviado a {} destinatario(s)",
                            message.safeId(), email.to().size()));
        });
    }
}
