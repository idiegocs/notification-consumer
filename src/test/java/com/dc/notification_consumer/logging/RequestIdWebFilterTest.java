package com.dc.notification_consumer.logging;

import com.dc.notification_consumer.config.RequestIdConfig;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El request id llega al log aunque la petición cambie de hilo: el controlador
 * de prueba registra una línea al empezar, otra tras un delay (hilo del
 * scheduler parallel) y otra tras publishOn(boundedElastic).
 */
@WebFluxTest(controllers = RequestIdWebFilterTest.EchoController.class)
@Import({RequestIdConfig.class, RequestIdWebFilter.class, RequestIdWebFilterTest.EchoController.class})
@ExtendWith(OutputCaptureExtension.class)
class RequestIdWebFilterTest {

    private static final String UUID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void usesTheReceivedRequestIdInResponseAndLogsAcrossThreads(CapturedOutput output) {
        webTestClient.get().uri("/echo").header("X-Request-Id", "abc-123").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Request-Id", "abc-123");

        assertThat(output.getOut())
                .containsPattern("\\[[^]]+\\] \\[abc-123\\] .*EchoController:\\d+ - inicio")
                .containsPattern("\\[parallel-\\d+\\] \\[abc-123\\] .*EchoController:\\d+ - tras el delay")
                .containsPattern("\\[boundedElastic-\\d+\\] \\[abc-123\\] .*EchoController:\\d+ - en boundedElastic");
    }

    @Test
    void generatesARequestIdWhenMissing(CapturedOutput output) {
        String requestId = webTestClient.get().uri("/echo").exchange()
                .expectStatus().isOk()
                .returnResult(String.class).getResponseHeaders().getFirst("X-Request-Id");

        assertThat(requestId).matches(UUID);
        assertThat(output.getOut()).contains("[" + requestId + "] ");
    }

    @Test
    void replacesAnInvalidRequestId() {
        for (String invalid : new String[]{"abc 123", "<script>", "a".repeat(65)}) {
            webTestClient.get().uri("/echo").header("X-Request-Id", invalid).exchange()
                    .expectStatus().isOk()
                    .expectHeader().value("X-Request-Id", value -> assertThat(value).matches(UUID));
        }
    }

    @Test
    void acceptsTheLongestValidRequestId() {
        String longest = "a".repeat(64);
        webTestClient.get().uri("/echo").header("X-Request-Id", longest).exchange()
                .expectHeader().valueEquals("X-Request-Id", longest);
    }

    @Slf4j
    @RestController
    static class EchoController {

        @GetMapping("/echo")
        Mono<String> echo() {
            log.info("inicio");
            return Mono.delay(Duration.ofMillis(5))
                    .doOnNext(tick -> log.info("tras el delay"))
                    .publishOn(Schedulers.boundedElastic())
                    .doOnNext(tick -> log.info("en boundedElastic"))
                    .thenReturn("ok");
        }
    }
}
