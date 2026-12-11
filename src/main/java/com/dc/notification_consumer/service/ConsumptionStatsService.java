package com.dc.notification_consumer.service;

import com.dc.notification_consumer.dto.ConsumptionStatsResponse;
import com.dc.notification_consumer.dto.ExchangeStatsResponse;
import com.dc.notification_consumer.dto.QueueStatsResponse;
import com.dc.notification_consumer.management.BrokerStatsClient;
import com.dc.notification_consumer.management.ExchangeStats;
import com.dc.notification_consumer.management.QueueStats;
import com.dc.notification_consumer.messaging.MessagingProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Clock;

/**
 * Estadísticas de consumo del exchange y la cola configurados
 * ({@code notification.messaging.*}). Las dos consultas al broker se hacen en
 * paralelo; si cualquiera falla, falla la respuesta con el mismo error
 * ({@code BrokerResourceNotFoundException} o {@code BrokerStatsUnavailableException}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConsumptionStatsService {

    private final BrokerStatsClient brokerStatsClient;
    private final MessagingProperties messagingProperties;
    private final Clock clock;

    public Mono<ConsumptionStatsResponse> stats() {
        return Mono.defer(() -> {
            log.info("Consultando estadísticas del exchange {} y la cola {}",
                    messagingProperties.exchange(), messagingProperties.queue());
            return Mono.zip(
                    brokerStatsClient.exchangeStats(messagingProperties.exchange()),
                    brokerStatsClient.queueStats(messagingProperties.queue()));
        }).map(stats -> new ConsumptionStatsResponse(
                toResponse(stats.getT1()), toResponse(stats.getT2()), clock.instant()));
    }

    private static ExchangeStatsResponse toResponse(ExchangeStats stats) {
        return new ExchangeStatsResponse(stats.name(), stats.type(), stats.publishedIn(), stats.publishedOut(),
                stats.publishInRate(), stats.publishOutRate());
    }

    private static QueueStatsResponse toResponse(QueueStats stats) {
        return new QueueStatsResponse(stats.name(), stats.messages(), stats.messagesReady(),
                stats.messagesUnacknowledged(), stats.consumers(), stats.delivered(), stats.acknowledged(),
                stats.redelivered(), stats.deliverRate(), stats.ackRate());
    }
}
