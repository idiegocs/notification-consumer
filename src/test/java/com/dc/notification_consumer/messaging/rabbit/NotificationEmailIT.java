package com.dc.notification_consumer.messaging.rabbit;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Saga completa de extremo a extremo: RabbitMQ y Mailpit (servidor SMTP de
 * pruebas que guarda los emails y los expone en su API HTTP) con
 * Testcontainers. Ningún email sale de Mailpit.
 * <p>
 * Todas las propiedades del correo se fijan aquí, con más prioridad que las
 * variables de entorno, para que el test nunca use la cuenta real de quien lo
 * ejecuta.
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class NotificationEmailIT extends AbstractNotificationConsumptionIT {

    private static final int SMTP_PORT = 1025;
    private static final int API_PORT = 8025;

    @SuppressWarnings("resource")
    static final GenericContainer<?> MAILPIT = new GenericContainer<>("axllent/mailpit:latest")
            .withExposedPorts(SMTP_PORT, API_PORT)
            .waitingFor(Wait.forHttp("/livez").forPort(API_PORT));

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @DynamicPropertySource
    static void emailToMailpit(DynamicPropertyRegistry registry) {
        MAILPIT.start();
        registry.add("notification.email.enabled", () -> "true");
        registry.add("notification.email.from", () -> "avisos@example.com");
        registry.add("notification.email.from-name", () -> "Notificaciones Pet");
        registry.add("notification.email.to", () -> "equipo@example.com,otro@example.com");
        registry.add("notification.email.subject-prefix", () -> "[Pet]");
        registry.add("spring.mail.host", MAILPIT::getHost);
        registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(SMTP_PORT));
        registry.add("spring.mail.username", () -> "");
        registry.add("spring.mail.password", () -> "");
        registry.add("spring.mail.properties[mail.smtp.auth]", () -> "false");
        registry.add("spring.mail.properties[mail.smtp.starttls.enable]", () -> "false");
        registry.add("spring.mail.properties[mail.smtp.starttls.required]", () -> "false");
        registry.add("spring.mail.properties[mail.smtp.connectiontimeout]", () -> "2000");
        registry.add("spring.mail.properties[mail.smtp.timeout]", () -> "2000");
        registry.add("spring.mail.properties[mail.smtp.writetimeout]", () -> "2000");
        // Este test no consulta estadísticas: nunca la API de management de desarrollo
        registry.add("notification.management.url", () -> "http://localhost:1");
    }

    @Test
    @Order(1)
    void aMessageFromPetSendsTheEmailAndIsAcknowledged(CapturedOutput output) throws Exception {
        publishLikePet("mail-1", petMessage("mail-1"));

        JsonNode summary = await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(500))
                .until(() -> mailpit("/api/v1/messages").path("messages").path(0), node -> !node.isMissingNode());

        assertThat(summary.path("Subject").asString()).isEqualTo("[Pet] Alta de mascota");
        assertThat(summary.path("From").path("Name").asString()).isEqualTo("Notificaciones Pet");
        assertThat(summary.path("From").path("Address").asString()).isEqualTo("avisos@example.com");
        assertThat(summary.path("To").findValuesAsString("Address"))
                .containsExactly("equipo@example.com", "otro@example.com");
        String text = mailpit("/api/v1/message/" + summary.path("ID").asString()).path("Text").asString();
        assertThat(text).contains("ID: mail-1").contains("Descripción: Alta de mascota").contains("\"petId\" : 7");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(output.getOut())
                .contains("Paso log de la notificación mail-1 completado")
                .contains("Email de la notificación mail-1 enviado a 2 destinatario(s)")
                .contains("Paso email de la notificación mail-1 completado")
                .contains("ACK enviado al broker para el mensaje mail-1"));
        assertThat(mailpit("/api/v1/messages").path("total").asInt()).as("un único email").isEqualTo(1);
        assertThat(petAdmin.getQueueInfo(QUEUE).getMessageCount()).isZero();
    }

    @Test
    @Order(2)
    void withoutMailServerTheMessageIsNotAcknowledgedAndTheFailedStepIsLogged(CapturedOutput output) {
        MAILPIT.stop();

        publishLikePet("mail-2", petMessage("mail-2"));

        // 3 intentos, se reencola; 3 intentos en la reentrega y se descarta
        await().atMost(Duration.ofSeconds(40)).untilAsserted(() -> assertThat(output.getOut())
                .contains("Error al enviar el email de la notificación mail-2 (intento 1 de 3)")
                .contains("Paso email de la notificación mail-2 ha fallado")
                .contains("Error al procesar el mensaje mail-2; se devuelve a la cola")
                .contains("Error al procesar el mensaje mail-2 en su reentrega; se descarta"));
        assertThat(output.getOut()).doesNotContain("ACK enviado al broker para el mensaje mail-2");
    }

    private static JsonNode mailpit(String path) throws Exception {
        URI uri = URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(API_PORT) + path);
        HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString());
        return JSON.readTree(response.body());
    }
}
