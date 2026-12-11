package com.dc.notification_consumer.service;

import com.dc.notification_consumer.dto.ConsumptionStatsResponse;
import com.dc.notification_consumer.dto.ExchangeStatsResponse;
import com.dc.notification_consumer.dto.QueueStatsResponse;
import com.dc.notification_consumer.management.BrokerResourceNotFoundException;
import com.dc.notification_consumer.management.BrokerStatsClient;
import com.dc.notification_consumer.management.BrokerStatsUnavailableException;
import com.dc.notification_consumer.management.ExchangeStats;
import com.dc.notification_consumer.management.QueueStats;
import com.dc.notification_consumer.messaging.MessagingProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.test.publisher.PublisherProbe;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsumptionStatsServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T16:00:00Z");

    private static final ExchangeStats EXCHANGE = new ExchangeStats("notify.exchange", "direct", 5, 4, 1.5, 1.25);
    private static final QueueStats QUEUE = new QueueStats("notify.messages", 7, 5, 2, 1, 6, 3, 1, 0.5, 0.25);

    @Mock
    private BrokerStatsClient brokerStatsClient;

    private ConsumptionStatsService service;

    @BeforeEach
    void setUp() {
        service = new ConsumptionStatsService(brokerStatsClient,
                new MessagingProperties("notify.exchange", "notify.messages", "notify.message"),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void mapsBrokerStatsFieldByField() {
        when(brokerStatsClient.exchangeStats("notify.exchange")).thenReturn(Mono.just(EXCHANGE));
        when(brokerStatsClient.queueStats("notify.messages")).thenReturn(Mono.just(QUEUE));

        StepVerifier.create(service.stats())
                .expectNext(new ConsumptionStatsResponse(
                        new ExchangeStatsResponse("notify.exchange", "direct", 5, 4, 1.5, 1.25),
                        new QueueStatsResponse("notify.messages", 7, 5, 2, 1, 6, 3, 1, 0.5, 0.25),
                        NOW))
                .verifyComplete();
    }

    @Test
    void queriesBothResourcesOnEachSubscription() {
        PublisherProbe<ExchangeStats> exchange = PublisherProbe.of(Mono.just(EXCHANGE));
        PublisherProbe<QueueStats> queue = PublisherProbe.of(Mono.just(QUEUE));
        when(brokerStatsClient.exchangeStats("notify.exchange")).thenReturn(exchange.mono());
        when(brokerStatsClient.queueStats("notify.messages")).thenReturn(queue.mono());

        StepVerifier.create(service.stats()).expectNextCount(1).verifyComplete();

        exchange.assertWasSubscribed();
        queue.assertWasSubscribed();
    }

    @Test
    void doesNothingUntilSubscribed() {
        service.stats();

        verifyNoInteractions(brokerStatsClient);
    }

    @Test
    void propagatesNotFound() {
        when(brokerStatsClient.exchangeStats("notify.exchange")).thenReturn(Mono.just(EXCHANGE));
        when(brokerStatsClient.queueStats("notify.messages"))
                .thenReturn(Mono.error(BrokerResourceNotFoundException.queue("notify.messages")));

        StepVerifier.create(service.stats())
                .expectError(BrokerResourceNotFoundException.class)
                .verify();
    }

    @Test
    void propagatesUnavailable() {
        when(brokerStatsClient.exchangeStats("notify.exchange"))
                .thenReturn(Mono.error(new BrokerStatsUnavailableException("caído")));
        when(brokerStatsClient.queueStats("notify.messages")).thenReturn(Mono.never());

        StepVerifier.create(service.stats())
                .expectError(BrokerStatsUnavailableException.class)
                .verify();
    }
}
