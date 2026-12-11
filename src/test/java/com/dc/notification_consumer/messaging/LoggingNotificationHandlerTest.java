package com.dc.notification_consumer.messaging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class LoggingNotificationHandlerTest {

    private final LoggingNotificationHandler handler = new LoggingNotificationHandler();

    @Test
    void logsIdDescriptionAndDetailAsCompactJson(CapturedOutput output) {
        InboundMessage message = new InboundMessage("a1", "Alta",
                JsonMapper.builder().build().readTree("{ \"petId\" : 7 }"));

        StepVerifier.create(handler.handle(message)).verifyComplete();

        assertThat(output).contains("INFO")
                .contains("Notificación recibida id=a1 description=Alta detail={\"petId\":7}");
    }

    @Test
    void doesNothingUntilSubscribed(CapturedOutput output) {
        handler.handle(new InboundMessage("b2", "Sin suscribir", null));

        assertThat(output).doesNotContain("b2");
    }
}
