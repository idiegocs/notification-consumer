package com.dc.notification_consumer.controller;

import com.dc.notification_consumer.ManagementApiTestConfiguration;
import com.dc.notification_consumer.dto.ConsumptionStatsResponse;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * GET /api/v1/stats contra la API de management real de un RabbitMQ de
 * Testcontainers. La API refresca sus estadísticas cada ~5 s, así que los
 * cambios se esperan con Awaitility.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(ManagementApiTestConfiguration.class)
class ConsumptionStatsIT {

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private RabbitAdmin rabbitAdmin;

    @Test
    void reflectsTheMessagesPublishedAndConsumed() {
        rabbitAdmin.initialize();
        ConsumptionStatsResponse before = stats();
        assertThat(before.exchange().name()).isEqualTo("notify.exchange");
        assertThat(before.exchange().type()).isEqualTo("direct");
        assertThat(before.queue().name()).isEqualTo("notify.messages");

        for (int i = 1; i <= 3; i++) {
            rabbitTemplate.convertAndSend("notify.exchange", "notify.message",
                    "{\"id\":\"it-" + i + "\",\"description\":\"IT\",\"detail\":{}}");
        }

        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofSeconds(1)).untilAsserted(() -> {
            ConsumptionStatsResponse after = stats();
            assertThat(after.exchange().publishedIn()).isEqualTo(before.exchange().publishedIn() + 3);
            // El consumidor de la aplicación los consume y confirma (ACK manual)
            assertThat(after.queue().delivered()).isEqualTo(before.queue().delivered() + 3);
            assertThat(after.queue().acknowledged()).isEqualTo(before.queue().acknowledged() + 3);
            assertThat(after.queue().messages()).isZero();
            assertThat(after.collectedAt()).isAfter(before.collectedAt());
        });
    }

    private ConsumptionStatsResponse stats() {
        return webTestClient.get().uri("/api/v1/stats").exchange()
                .expectStatus().isOk()
                .expectBody(ConsumptionStatsResponse.class)
                .returnResult().getResponseBody();
    }
}
