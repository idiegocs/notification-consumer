package com.dc.notification_consumer.service;

import com.dc.notification_consumer.client.BrokerStatsClient;
import com.dc.notification_consumer.config.MessagingProperties;
import com.dc.notification_consumer.model.ConsumptionStats;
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

    public Mono<ConsumptionStats> stats() {
        return Mono.defer(() -> {
            log.info("Consultando estadísticas del exchange {} y la cola {}",
                    messagingProperties.exchange(), messagingProperties.queue());
            return Mono.zip(
                    brokerStatsClient.exchangeStats(messagingProperties.exchange()),
                    brokerStatsClient.queueStats(messagingProperties.queue()));
        }).map(stats -> new ConsumptionStats(stats.getT1(), stats.getT2(), clock.instant()));
    }
}
