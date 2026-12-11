package com.dc.notification_consumer.client;

import com.dc.notification_consumer.exception.BrokerResourceNotFoundException;
import com.dc.notification_consumer.exception.BrokerStatsUnavailableException;
import com.dc.notification_consumer.model.ExchangeStats;
import com.dc.notification_consumer.model.QueueStats;
import reactor.core.publisher.Mono;

/**
 * Consulta las estadísticas que el broker mantiene de un exchange y de una
 * cola. Los contadores son del broker (incluyen a todos los productores y
 * consumidores) y se reinician cuando el broker se reinicia.
 * <p>
 * Los {@code Mono} terminan con {@link BrokerResourceNotFoundException} si el
 * recurso no existe y con {@link BrokerStatsUnavailableException} si no se
 * pueden obtener las estadísticas.
 */
public interface BrokerStatsClient {

    Mono<ExchangeStats> exchangeStats(String exchange);

    Mono<QueueStats> queueStats(String queue);
}
