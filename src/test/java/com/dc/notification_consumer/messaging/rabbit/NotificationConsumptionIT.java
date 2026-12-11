package com.dc.notification_consumer.messaging.rabbit;

import com.dc.notification_consumer.dto.ConsumptionStatsResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Consumo de extremo a extremo contra un RabbitMQ real con la topología ya
 * creada por pet: la aplicación arranca (sin 406), registra y confirma los
 * mensajes, descarta los inválidos y GET /api/v1/stats muestra el consumidor.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class NotificationConsumptionIT extends AbstractNotificationConsumptionIT {

    @DynamicPropertySource
    static void managementApi(DynamicPropertyRegistry registry) {
        registry.add("notification.management.url", RABBIT::getHttpUrl);
        registry.add("notification.management.username", RABBIT::getAdminUsername);
        registry.add("notification.management.password", RABBIT::getAdminPassword);
    }

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private ReactiveNotificationConsumer consumer;

    @Test
    void startsOnTopOfThePetTopologyAndConsumesItsMessages(CapturedOutput output) {
        assertThat(consumer.isRunning()).isTrue();
        assertThat(petAdmin.getQueueInfo(QUEUE)).as("cola de pet").isNotNull();

        publishLikePet("it-1", petMessage("it-1"));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(output.getOut())
                .contains("[it-1] c.d.n.s.LoggingNotificationService")
                .contains("Notificación recibida id=it-1 description=Alta de mascota detail={\"petId\":7}")
                .contains("ACK enviado al broker para el mensaje it-1"));
        assertThat(output.getOut()).doesNotContain("PRECONDITION_FAILED");

        // Las estadísticas de management se refrescan cada ~5 s
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofSeconds(1)).untilAsserted(() -> {
            ConsumptionStatsResponse stats = stats();
            assertThat(stats.queue().consumers()).isGreaterThanOrEqualTo(1);
            assertThat(stats.queue().acknowledged()).isGreaterThanOrEqualTo(1);
            assertThat(stats.queue().messages()).as("ni pendientes ni sin confirmar").isZero();
        });
    }

    @Test
    void discardsAnInvalidMessageAndKeepsConsuming(CapturedOutput output) {
        publish("bad-1", "esto no es json");
        publishLikePet("it-2", petMessage("it-2"));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(output.getOut())
                .contains("Mensaje bad-1 descartado (no se reencola)")
                .contains("Cuerpo: esto no es json")
                .contains("ACK enviado al broker para el mensaje it-2"));

        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofSeconds(1)).untilAsserted(() ->
                assertThat(stats().queue().messages()).as("el inválido no vuelve a la cola").isZero());
        assertThat(petAdmin.getQueueInfo(QUEUE).getMessageCount()).isZero();
    }

    private ConsumptionStatsResponse stats() {
        return webTestClient.get().uri("/api/v1/stats").exchange()
                .expectStatus().isOk()
                .expectBody(ConsumptionStatsResponse.class)
                .returnResult().getResponseBody();
    }
}
