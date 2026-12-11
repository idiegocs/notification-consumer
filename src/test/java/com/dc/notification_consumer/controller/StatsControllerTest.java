package com.dc.notification_consumer.controller;

import com.dc.notification_consumer.exception.BrokerResourceNotFoundException;
import com.dc.notification_consumer.exception.BrokerStatsUnavailableException;
import com.dc.notification_consumer.mapper.ConsumptionStatsMapper;
import com.dc.notification_consumer.model.ConsumptionStats;
import com.dc.notification_consumer.model.ExchangeStats;
import com.dc.notification_consumer.model.QueueStats;
import com.dc.notification_consumer.service.ConsumptionStatsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@WebFluxTest(StatsController.class)
@Import(ConsumptionStatsMapper.class)
class StatsControllerTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private ConsumptionStatsService consumptionStatsService;

    @Test
    void returnsTheStatsWithPublicFieldNames() {
        when(consumptionStatsService.stats()).thenReturn(Mono.just(new ConsumptionStats(
                new ExchangeStats("notify.exchange", "direct", 5, 4, 1.5, 1.25),
                new QueueStats("notify.messages", 7, 5, 2, 1, 6, 3, 1, 0.5, 0.25),
                Instant.parse("2026-12-11T16:00:00Z"))));

        webTestClient.get().uri("/api/v1/stats").exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.exchange.name").isEqualTo("notify.exchange")
                .jsonPath("$.exchange.type").isEqualTo("direct")
                .jsonPath("$.exchange.publishedIn").isEqualTo(5)
                .jsonPath("$.exchange.publishedOut").isEqualTo(4)
                .jsonPath("$.exchange.publishInRate").isEqualTo(1.5)
                .jsonPath("$.exchange.publishOutRate").isEqualTo(1.25)
                .jsonPath("$.queue.name").isEqualTo("notify.messages")
                .jsonPath("$.queue.messages").isEqualTo(7)
                .jsonPath("$.queue.messagesReady").isEqualTo(5)
                .jsonPath("$.queue.messagesUnacknowledged").isEqualTo(2)
                .jsonPath("$.queue.consumers").isEqualTo(1)
                .jsonPath("$.queue.delivered").isEqualTo(6)
                .jsonPath("$.queue.acknowledged").isEqualTo(3)
                .jsonPath("$.queue.redelivered").isEqualTo(1)
                .jsonPath("$.queue.deliverRate").isEqualTo(0.5)
                .jsonPath("$.queue.ackRate").isEqualTo(0.25)
                .jsonPath("$.collectedAt").isEqualTo("2026-12-11T16:00:00Z");
    }

    @Test
    void missingQueueIsA404Problem() {
        when(consumptionStatsService.stats())
                .thenReturn(Mono.error(BrokerResourceNotFoundException.queue("notify.messages")));

        webTestClient.get().uri("/api/v1/stats").exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(404)
                .jsonPath("$.title").isEqualTo("Recurso no encontrado en el broker")
                .jsonPath("$.detail").isEqualTo("No existe la cola 'notify.messages' en el broker");
    }

    @Test
    void unavailableStatsAreA503ProblemWithoutBrokerDetails() {
        when(consumptionStatsService.stats()).thenReturn(Mono.error(new BrokerStatsUnavailableException(
                "La API de management en http://localhost:15672 ha respondido 401 para el usuario guest")));

        String body = webTestClient.get().uri("/api/v1/stats").exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(body)
                .contains("\"status\":503")
                .contains("Las estadísticas del broker no están disponibles en este momento")
                .doesNotContain("localhost", "15672", "guest", "401");
    }
}
