package com.dc.notification_consumer.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Aplicación completa (sin Docker) con la API de management en un puerto
 * cerrado: el endpoint responde 503 sin detalles del broker.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.rabbitmq.port=1",
        "notification.management.url=http://localhost:1"})
@AutoConfigureWebTestClient
class StatsEndpointUnavailableTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void respondsServiceUnavailableWhenTheManagementApiIsDown() {
        webTestClient.get().uri("/api/v1/stats").exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.detail").isEqualTo("Las estadísticas del broker no están disponibles en este momento");
    }
}
