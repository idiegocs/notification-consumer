package com.dc.notification_consumer.client.rabbit;

import com.dc.notification_consumer.client.BrokerStatsClient;
import com.dc.notification_consumer.client.rabbit.ManagementApiModel.Exchange;
import com.dc.notification_consumer.client.rabbit.ManagementApiModel.MessageStats;
import com.dc.notification_consumer.client.rabbit.ManagementApiModel.Queue;
import com.dc.notification_consumer.config.ManagementProperties;
import com.dc.notification_consumer.exception.BrokerResourceNotFoundException;
import com.dc.notification_consumer.exception.BrokerStatsUnavailableException;
import com.dc.notification_consumer.model.ExchangeStats;
import com.dc.notification_consumer.model.QueueStats;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitConnectionDetails;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.function.Function;

import static com.dc.notification_consumer.client.rabbit.ManagementApiModel.count;
import static com.dc.notification_consumer.client.rabbit.ManagementApiModel.rate;

/**
 * Estadísticas desde la API HTTP de RabbitMQ Management
 * ({@code GET /api/exchanges/{vhost}/{name}} y {@code /api/queues/{vhost}/{name}}).
 * <p>
 * El vhost es el de la conexión AMQP y se pasa como variable de URI, así que
 * {@code /} viaja como {@code %2F}. Los timeouts son los de
 * {@code spring.http.clients.*}. Los fallos se registran con su causa y la URL,
 * que no deben llegar al cliente.
 */
@Slf4j
@Component
public class RabbitManagementClient implements BrokerStatsClient {

    private static final String EXCHANGE_PATH = "/api/exchanges/{vhost}/{name}";
    private static final String QUEUE_PATH = "/api/queues/{vhost}/{name}";

    private final WebClient webClient;
    private final String virtualHost;
    private final String baseUrl;

    public RabbitManagementClient(WebClient.Builder builder, ManagementProperties properties,
                                  RabbitConnectionDetails connectionDetails) {
        this.baseUrl = properties.url().toString();
        this.webClient = builder.clone()
                .baseUrl(baseUrl)
                .defaultHeaders(headers -> headers.setBasicAuth(properties.username(), properties.password()))
                .build();
        String vhost = connectionDetails.getVirtualHost();
        this.virtualHost = vhost == null || vhost.isBlank() ? "/" : vhost;
    }

    @Override
    public Mono<ExchangeStats> exchangeStats(String exchange) {
        return get(EXCHANGE_PATH, exchange, Exchange.class, BrokerResourceNotFoundException::exchange)
                .map(RabbitManagementClient::toExchangeStats);
    }

    @Override
    public Mono<QueueStats> queueStats(String queue) {
        return get(QUEUE_PATH, queue, Queue.class, BrokerResourceNotFoundException::queue)
                .map(RabbitManagementClient::toQueueStats);
    }

    private <T> Mono<T> get(String path, String name, Class<T> type,
                            Function<String, BrokerResourceNotFoundException> notFound) {
        return webClient.get().uri(path, virtualHost, name)
                .retrieve()
                .onStatus(status -> status.isSameCodeAs(HttpStatus.NOT_FOUND),
                        response -> Mono.error(notFound.apply(name)))
                .onStatus(HttpStatusCode::isError,
                        response -> Mono.error(new BrokerStatsUnavailableException(
                                "La API de management en " + baseUrl + " ha respondido " + response.statusCode()
                                        + " a " + path.replace("{vhost}", virtualHost).replace("{name}", name))))
                .bodyToMono(type)
                // Conexión, timeout o respuesta que no es el JSON esperado (p. ej. HTML de un proxy)
                .onErrorMap(ex -> !(ex instanceof BrokerResourceNotFoundException
                                || ex instanceof BrokerStatsUnavailableException),
                        ex -> new BrokerStatsUnavailableException(
                                "No se puede consultar la API de management en " + baseUrl + ": " + ex.getMessage(), ex))
                .doOnError(BrokerStatsUnavailableException.class, ex -> log.warn(ex.getMessage()));
    }

    private static ExchangeStats toExchangeStats(Exchange exchange) {
        MessageStats stats = exchange.messageStats() == null ? MessageStats.EMPTY : exchange.messageStats();
        return new ExchangeStats(
                exchange.name(),
                exchange.type(),
                count(stats.publishIn()),
                count(stats.publishOut()),
                rate(stats.publishInDetails()),
                rate(stats.publishOutDetails()));
    }

    private static QueueStats toQueueStats(Queue queue) {
        MessageStats stats = queue.messageStats() == null ? MessageStats.EMPTY : queue.messageStats();
        return new QueueStats(
                queue.name(),
                count(queue.messages()),
                count(queue.messagesReady()),
                count(queue.messagesUnacknowledged()),
                queue.consumers() == null ? 0 : queue.consumers(),
                count(stats.deliverGet()),
                count(stats.ack()),
                count(stats.redeliver()),
                rate(stats.deliverGetDetails()),
                rate(stats.ackDetails()));
    }
}
