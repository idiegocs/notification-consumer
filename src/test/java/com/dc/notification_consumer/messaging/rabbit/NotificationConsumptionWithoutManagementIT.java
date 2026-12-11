package com.dc.notification_consumer.messaging.rabbit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Independencia del consumo: con la API de management inaccesible (puerto
 * cerrado) las estadísticas responden 503, pero los mensajes se siguen
 * consumiendo por AMQP.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "notification.management.url=http://localhost:1")
@AutoConfigureWebTestClient
class NotificationConsumptionWithoutManagementIT extends AbstractNotificationConsumptionIT {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void statsAreUnavailableButMessagesAreStillConsumed(CapturedOutput output) {
        webTestClient.get().uri("/api/v1/stats").exchange()
                .expectStatus().isEqualTo(503);

        publishLikePet("it-3", petMessage("it-3"));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(output.getOut())
                .contains("Notificación recibida id=it-3")
                .contains("ACK enviado al broker para el mensaje it-3"));
    }
}
