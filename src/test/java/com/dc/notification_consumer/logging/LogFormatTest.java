package com.dc.notification_consumer.logging;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Formato de log4j2.xml en consola: fecha con zona, nivel, [hilo], [requestId],
 * clase abreviada:línea y mensaje.
 */
@ExtendWith(OutputCaptureExtension.class)
class LogFormatTest {

    private static final Logger log = LoggerFactory.getLogger(LogFormatTest.class);

    /** fecha con zona · nivel (con o sin color) · [hilo] · [requestId] · clase:línea - mensaje */
    private static final String LINE = "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}[+-]\\d{2}:\\d{2} "
            + "(\\u001B\\[[;\\d]*m)?INFO ?(\\u001B\\[m)? +\\[%s\\] \\[%s\\] c\\.d\\.n\\.l\\.LogFormatTest:\\d+ - %s";

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void lineIncludesThreadRequestIdClassAndLine(CapturedOutput output) {
        MDC.put("requestId", "abc-123");

        log.info("Mensaje de prueba");

        assertThat(output.getOut()).containsPattern(
                LINE.formatted(Thread.currentThread().getName(), "abc-123", "Mensaje de prueba"));
    }

    @Test
    void requestIdIsEmptyOutsideARequest(CapturedOutput output) {
        log.info("Sin petición");

        assertThat(output.getOut()).containsPattern(
                LINE.formatted(Thread.currentThread().getName(), "", "Sin petición"));
    }

    @Test
    void lineBreaksInTheMessageCannotForgeLogLines(CapturedOutput output) {
        log.info("Descripción: hola\n2026-12-11T10:00:00.000+00:00 INFO  [main] [] falso - línea falsa");

        assertThat(output.getOut())
                .contains("Descripción: hola\\n2026-12-11T10:00:00.000+00:00 INFO  [main] [] falso - línea falsa")
                .doesNotContainPattern("(?m)^2026-12-11T10:00:00\\.000\\+00:00 INFO");
    }
}
