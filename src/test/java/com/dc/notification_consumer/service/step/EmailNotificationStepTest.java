package com.dc.notification_consumer.service.step;

import com.dc.notification_consumer.client.EmailSender;
import com.dc.notification_consumer.config.EmailSettings;
import com.dc.notification_consumer.model.EmailMessage;
import com.dc.notification_consumer.model.NotificationMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class EmailNotificationStepTest {

    private static final EmailSettings SETTINGS = new EmailSettings("avisos@example.com", "Notificaciones Pet",
            List.of("a@example.com", "b@example.com"), "[Pet]");
    private static final NotificationMessage MESSAGE = new NotificationMessage("a1", "Alta", null);

    private final EmailSender emailSender = mock(EmailSender.class);
    private final EmailNotificationStep step = new EmailNotificationStep(emailSender, SETTINGS);

    /** Un envío que falla las primeras {@code failures} suscripciones y luego funciona. */
    private Mono<Void> failingFirst(int failures, AtomicInteger attempts) {
        return Mono.defer(() -> attempts.incrementAndGet() <= failures
                ? Mono.error(new MailSendException("SMTP no disponible"))
                : Mono.empty());
    }

    @Test
    void isTheEmailStep() {
        assertThat(step.name()).isEqualTo("email");
    }

    @Test
    void sendsTheNotificationEmailOnceAndLogsHowManyRecipients(CapturedOutput output) {
        when(emailSender.send(any())).thenReturn(Mono.empty());

        StepVerifier.create(step.execute(MESSAGE)).verifyComplete();

        ArgumentCaptor<EmailMessage> email = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender, times(1)).send(email.capture());
        assertThat(email.getValue().subject()).isEqualTo("[Pet] Alta");
        assertThat(email.getValue().to()).containsExactly("a@example.com", "b@example.com");
        assertThat(output.getOut())
                .contains("Email de la notificación a1 enviado a 2 destinatario(s)")
                .doesNotContain("a@example.com");
    }

    @Test
    void aTransientFailureIsRetriedAndTheEmailIsSentOnce(CapturedOutput output) {
        AtomicInteger attempts = new AtomicInteger();
        when(emailSender.send(any())).thenReturn(failingFirst(1, attempts));

        StepVerifier.withVirtualTime(() -> step.execute(MESSAGE))
                .thenAwait(Duration.ofSeconds(10))
                .verifyComplete();

        assertThat(attempts).hasValue(2);
        assertThat(output.getOut())
                .contains("WARN")
                .contains("Error al enviar el email de la notificación a1 (intento 1 de 3): SMTP no disponible; se reintenta")
                .contains("enviado a 2 destinatario(s)");
    }

    @Test
    void failsAfterThreeAttemptsWithTheOriginalError(CapturedOutput output) {
        AtomicInteger attempts = new AtomicInteger();
        when(emailSender.send(any())).thenReturn(failingFirst(Integer.MAX_VALUE, attempts));

        StepVerifier.withVirtualTime(() -> step.execute(MESSAGE))
                .thenAwait(Duration.ofSeconds(30))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOf(MailSendException.class)
                        .hasMessage("SMTP no disponible"))
                .verify();

        assertThat(attempts).hasValue(3);
        assertThat(output.getOut())
                .contains("(intento 1 de 3)")
                .contains("(intento 2 de 3)")
                .doesNotContain("(intento 3 de 3)")
                .doesNotContain("enviado a");
    }

    @Test
    void anAttemptThatNeverEndsIsCutAfter15SecondsAndRetried(CapturedOutput output) {
        AtomicInteger attempts = new AtomicInteger();
        when(emailSender.send(any())).thenReturn(Mono.defer(() -> {
            attempts.incrementAndGet();
            return Mono.never();
        }));

        StepVerifier.withVirtualTime(() -> step.execute(MESSAGE))
                .expectSubscription()
                .thenAwait(Duration.ofSeconds(14))
                .then(() -> assertThat(attempts).as("sigue en el primer intento").hasValue(1))
                .thenAwait(Duration.ofSeconds(2))
                .then(() -> assertThat(attempts).as("cortado a los 15 s; espera antes de reintentar").hasValue(1))
                .thenAwait(Duration.ofSeconds(60))
                .expectError(java.util.concurrent.TimeoutException.class)
                .verify();

        assertThat(attempts).hasValue(3);
        assertThat(output.getOut()).contains("(intento 1 de 3)").contains("(intento 2 de 3)");
    }

    @Test
    void waitsBetweenRetries() {
        AtomicInteger attempts = new AtomicInteger();
        when(emailSender.send(any())).thenReturn(failingFirst(Integer.MAX_VALUE, attempts));

        StepVerifier.withVirtualTime(() -> step.execute(MESSAGE))
                .expectSubscription()
                .then(() -> assertThat(attempts).hasValue(1))
                .thenAwait(Duration.ofMillis(100))
                .then(() -> assertThat(attempts).as("no reintenta sin esperar").hasValue(1))
                .thenAwait(Duration.ofSeconds(30))
                .expectError(MailSendException.class)
                .verify();
    }

    @Test
    void doesNothingUntilSubscribed() {
        step.execute(MESSAGE);

        verify(emailSender, times(0)).send(any());
    }
}
