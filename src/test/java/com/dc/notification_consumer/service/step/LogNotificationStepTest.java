package com.dc.notification_consumer.service.step;

import com.dc.notification_consumer.model.NotificationMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class LogNotificationStepTest {

    private final LogNotificationStep step = new LogNotificationStep();

    @Test
    void isTheLogStep() {
        assertThat(step.name()).isEqualTo("log");
    }

    @Test
    void logsIdDescriptionAndDetailAsCompactJson(CapturedOutput output) {
        NotificationMessage message = new NotificationMessage("a1", "Alta",
                JsonMapper.builder().build().readTree("{ \"petId\" : 7 }"));

        StepVerifier.create(step.execute(message)).verifyComplete();

        assertThat(output).contains("INFO")
                .contains("c.d.n.s.s.LogNotificationStep")
                .contains("Notificación recibida id=a1 description=Alta detail={\"petId\":7}");
    }

    @Test
    void doesNothingUntilSubscribed(CapturedOutput output) {
        step.execute(new NotificationMessage("b2", "Sin suscribir", null));

        assertThat(output).doesNotContain("b2");
    }
}
