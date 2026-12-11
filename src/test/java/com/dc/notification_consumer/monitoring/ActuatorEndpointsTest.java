package com.dc.notification_consumer.monitoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Endpoints de Actuator sin broker: RabbitMQ apunta a un puerto cerrado, así
 * que el componente rabbit está DOWN y nunca se toca el broker de desarrollo.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.rabbitmq.port=1")
@AutoConfigureWebTestClient
class ActuatorEndpointsTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void healthIsDownWithRabbitComponentWithoutDetailsAndWithoutMail() {
        webTestClient.get().uri("/actuator/health").exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectBody()
                .jsonPath("$.status").isEqualTo("DOWN")
                .jsonPath("$.components.rabbit.status").isEqualTo("DOWN")
                .jsonPath("$.components.rabbit.details").doesNotExist()
                // El health del SMTP está desactivado por defecto (MAIL_HEALTH_ENABLED)
                .jsonPath("$.components.mail").doesNotExist();
    }

    @Test
    void infoShowsOnlyTheJavaVersion() {
        webTestClient.get().uri("/actuator/info").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.java.version").isEqualTo(System.getProperty("java.version"))
                .jsonPath("$.java.jvm").doesNotExist()
                .jsonPath("$.java.vendor").doesNotExist()
                .jsonPath("$.java.runtime").doesNotExist()
                .jsonPath("$.os.name").exists();
    }

    /** La versión llega del pom vía surefire (project.version), no de build-info. */
    @Test
    void infoShowsTheComponentVersionFromThePom() {
        String pomVersion = System.getProperty("project.version");
        assertThat(pomVersion).as("project.version (surefire)").isNotBlank();

        webTestClient.get().uri("/actuator/info").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.build.version").isEqualTo(pomVersion)
                .jsonPath("$.build.artifact").isEqualTo("notification-consumer")
                .jsonPath("$.build.name").isEqualTo("notification-consumer")
                .jsonPath("$.build.time").exists();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/env", "/actuator/beans", "/actuator/configprops", "/actuator/metrics"})
    void onlyHealthAndInfoAreExposed(String path) {
        webTestClient.get().uri(path).exchange().expectStatus().isNotFound();
    }
}
