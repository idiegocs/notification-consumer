package com.dc.notification_consumer.service;

import com.dc.notification_consumer.logging.RequestIdContext;
import com.dc.notification_consumer.model.NotificationMessage;
import com.dc.notification_consumer.service.step.LogNotificationStep;
import com.dc.notification_consumer.service.step.NotificationStep;
import com.dc.notification_consumer.service.step.NotificationStepException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.test.publisher.PublisherProbe;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class NotificationSagaTest {

    private static final NotificationMessage MESSAGE = new NotificationMessage("a1", "Alta", null);

    @BeforeAll
    static void installRequestIdPropagation() {
        // En la aplicación lo hace RequestIdConfig al arrancar
        RequestIdContext.install();
    }

    /** Paso de prueba con nombre y comportamiento dados. */
    private static NotificationStep step(String name, Function<NotificationMessage, Mono<Void>> behaviour) {
        return new NotificationStep() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public Mono<Void> execute(NotificationMessage message) {
                return behaviour.apply(message);
            }
        };
    }

    @Test
    void runsTheStepsInOrderAndEachOneAfterThePreviousFinishes() {
        List<String> events = new CopyOnWriteArrayList<>();
        NotificationStep slow = step("primero", message -> Mono.delay(Duration.ofMillis(100))
                .doOnSubscribe(s -> events.add("primero:inicio"))
                .then(Mono.fromRunnable(() -> events.add("primero:fin"))));
        NotificationStep fast = step("segundo", message -> Mono.fromRunnable(() -> events.add("segundo:inicio")));

        StepVerifier.create(new NotificationSaga(List.of(slow, fast)).handle(MESSAGE)).verifyComplete();

        assertThat(events).containsExactly("primero:inicio", "primero:fin", "segundo:inicio");
    }

    @Test
    void aFailingStepStopsTheFollowingOnesAndIsIdentified() {
        PublisherProbe<Void> next = PublisherProbe.empty();
        NotificationStep failing = step("email", message -> Mono.error(new IllegalStateException("SMTP caído")));
        NotificationStep following = step("siguiente", message -> next.mono());

        StepVerifier.create(new NotificationSaga(List.of(failing, following)).handle(MESSAGE))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(NotificationStepException.class)
                            .hasMessageContaining("'email'")
                            .hasMessageContaining("a1")
                            .hasCauseInstanceOf(IllegalStateException.class);
                    assertThat(((NotificationStepException) error).getStepName()).isEqualTo("email");
                })
                .verify();

        next.assertWasNotSubscribed();
    }

    @Test
    void logsTheResultAndDurationOfEachStepWithTheRequestId(CapturedOutput output) {
        NotificationSaga saga = new NotificationSaga(List.of(new LogNotificationStep(),
                step("email", message -> Mono.error(new IllegalStateException("SMTP caído")))));

        StepVerifier.create(saga.handle(MESSAGE).contextWrite(context -> context.put(RequestIdContext.KEY, "a1")))
                .expectError(NotificationStepException.class)
                .verify();

        assertThat(output.getOut())
                .containsPattern("INFO.*\\[a1] c\\.d\\.n\\.s\\.NotificationSaga:\\d+ - "
                        + "Paso log de la notificación a1 completado en \\d+ ms")
                .containsPattern("ERROR.*\\[a1] c\\.d\\.n\\.s\\.NotificationSaga:\\d+ - "
                        + "Paso email de la notificación a1 ha fallado tras \\d+ ms: SMTP caído");
    }

    @Test
    void anUnsafeIdIsNotWrittenToTheStepLogNorToTheException(CapturedOutput output) {
        NotificationMessage forged = new NotificationMessage("x\nINFO falso - ACK enviado", "Alta", null);
        NotificationSaga saga = new NotificationSaga(List.of(
                step("email", message -> Mono.error(new IllegalStateException("SMTP caído")))));

        StepVerifier.create(saga.handle(forged))
                .expectErrorSatisfies(error -> assertThat(error)
                        .hasMessageContaining("(id no válido)")
                        .hasMessageNotContaining("INFO falso"))
                .verify();

        assertThat(output.getOut())
                .contains("Paso email de la notificación (id no válido) ha fallado")
                .doesNotContain("INFO falso");
    }

    @Test
    void withOnlyTheLogStepOnlyLogs(CapturedOutput output) {
        NotificationSaga saga = new NotificationSaga(List.of(new LogNotificationStep()));

        StepVerifier.create(saga.handle(MESSAGE)).verifyComplete();

        assertThat(saga.stepNames()).containsExactly("log");
        assertThat(output.getOut()).contains("Notificación recibida id=a1").doesNotContain("Paso email");
    }

    @Test
    void doesNothingUntilSubscribed() {
        PublisherProbe<Void> probe = PublisherProbe.empty();
        NotificationSaga saga = new NotificationSaga(List.of(step("log", message -> probe.mono())));

        saga.handle(MESSAGE);

        probe.assertWasNotSubscribed();
    }
}
