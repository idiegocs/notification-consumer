package com.dc.notification_consumer.monitoring;

import com.dc.notification_consumer.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Health de Actuator con un RabbitMQ real y desechable (Testcontainers).
 * El caso sin broker (DOWN) está en ActuatorEndpointsTest.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(TestcontainersConfiguration.class)
class ActuatorIT {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void healthIsUpWithRabbitComponentWithoutDetails() {
        webTestClient.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.components.rabbit.status").isEqualTo("UP")
                .jsonPath("$.components.rabbit.details").doesNotExist();
    }
}
