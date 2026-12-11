package com.dc.notification_consumer.client.rabbit;

import com.dc.notification_consumer.config.ManagementProperties;
import com.dc.notification_consumer.exception.BrokerResourceNotFoundException;
import com.dc.notification_consumer.exception.BrokerStatsUnavailableException;
import com.dc.notification_consumer.model.ExchangeStats;
import com.dc.notification_consumer.model.QueueStats;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitConnectionDetails;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Cliente de la API de management sin HTTP real: el WebClient usa un
 * ExchangeFunction que registra la petición y devuelve la respuesta preparada.
 * Las respuestas 200 son las del broker de desarrollo (src/test/resources/management).
 */
class RabbitManagementClientTest {

    private static final URI BASE_URL = URI.create("http://broker:15672");

    private final List<ClientRequest> requests = new ArrayList<>();

    private RabbitManagementClient client(ExchangeFunction exchangeFunction) {
        RabbitConnectionDetails connectionDetails = mock(RabbitConnectionDetails.class);
        when(connectionDetails.getVirtualHost()).thenReturn("/");
        ExchangeFunction recording = request -> {
            requests.add(request);
            return exchangeFunction.exchange(request);
        };
        return new RabbitManagementClient(WebClient.builder().exchangeFunction(recording),
                new ManagementProperties(BASE_URL, "monitor", "secreto"), connectionDetails);
    }

    private static ExchangeFunction respond(HttpStatus status, String body) {
        return request -> Mono.just(ClientResponse.create(status)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(body)
                .build());
    }

    private static String fixture(String name) throws IOException {
        return new ClassPathResource("management/" + name).getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void mapsTheExchangeStatsReturnedByTheBroker() throws IOException {
        StepVerifier.create(client(respond(HttpStatus.OK, fixture("exchange-notify.json")))
                        .exchangeStats("notify.exchange"))
                .expectNext(new ExchangeStats("notify.exchange", "direct", 5, 5, 0.0, 0.0))
                .verifyComplete();
    }

    @Test
    void mapsTheQueueStatsReturnedByTheBroker() throws IOException {
        StepVerifier.create(client(respond(HttpStatus.OK, fixture("queue-notify.json")))
                        .queueStats("notify.messages"))
                .expectNext(new QueueStats("notify.messages", 5, 5, 0, 0, 6, 0, 1, 0.0, 0.0))
                .verifyComplete();
    }

    @Test
    void requestsTheEncodedVhostWithBasicAuth() throws IOException {
        StepVerifier.create(client(respond(HttpStatus.OK, fixture("queue-notify.json")))
                        .queueStats("notify.messages"))
                .expectNextCount(1)
                .verifyComplete();

        ClientRequest request = requests.getFirst();
        assertThat(request.method()).isEqualTo(HttpMethod.GET);
        assertThat(request.url()).hasToString("http://broker:15672/api/queues/%2F/notify.messages");
        assertThat(request.headers().getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Basic "
                + Base64.getEncoder().encodeToString("monitor:secreto".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void countersAndRatesAreZeroWithoutActivity() {
        String withoutStats = """
                {"name":"notify.exchange","type":"direct","durable":true}""";

        StepVerifier.create(client(respond(HttpStatus.OK, withoutStats)).exchangeStats("notify.exchange"))
                .expectNext(new ExchangeStats("notify.exchange", "direct", 0, 0, 0.0, 0.0))
                .verifyComplete();
    }

    @Test
    void queueWithoutActivityHasZeroCounters() {
        String withoutStats = """
                {"name":"notify.messages","messages":0,"consumers":0}""";

        StepVerifier.create(client(respond(HttpStatus.OK, withoutStats)).queueStats("notify.messages"))
                .expectNext(new QueueStats("notify.messages", 0, 0, 0, 0, 0, 0, 0, 0.0, 0.0))
                .verifyComplete();
    }

    @Test
    void missingQueueIsNotFound() {
        StepVerifier.create(client(respond(HttpStatus.NOT_FOUND, "{\"error\":\"not_found\",\"reason\":\"Not Found\"}"))
                        .queueStats("no.existe"))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOf(BrokerResourceNotFoundException.class)
                        .hasMessage("No existe la cola 'no.existe' en el broker"))
                .verify();
    }

    @Test
    void missingExchangeIsNotFound() {
        StepVerifier.create(client(respond(HttpStatus.NOT_FOUND, "{}")).exchangeStats("no.existe"))
                .expectErrorMessage("No existe el exchange 'no.existe' en el broker")
                .verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 500, 503})
    void errorStatusesMakeStatsUnavailable(int status) {
        StepVerifier.create(client(respond(HttpStatus.valueOf(status), "{}")).queueStats("notify.messages"))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOf(BrokerStatsUnavailableException.class)
                        .hasMessageContaining(String.valueOf(status)))
                .verify();
    }

    @Test
    void connectionFailureMakesStatsUnavailable() {
        ExchangeFunction refused = request -> Mono.error(new WebClientRequestException(
                new ConnectException("Connection refused"), request.method(), request.url(), request.headers()));

        StepVerifier.create(client(refused).exchangeStats("notify.exchange"))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOf(BrokerStatsUnavailableException.class)
                        .hasCauseInstanceOf(WebClientRequestException.class))
                .verify();
    }

    @Test
    void unexpectedResponseBodyMakesStatsUnavailable() {
        ExchangeFunction loginPage = request -> Mono.just(ClientResponse.create(HttpStatus.OK)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_HTML_VALUE)
                .body("<html>Login</html>")
                .build());

        StepVerifier.create(client(loginPage).queueStats("notify.messages"))
                .expectError(BrokerStatsUnavailableException.class)
                .verify();
    }

    @Test
    void truncatedJsonMakesStatsUnavailable() {
        StepVerifier.create(client(respond(HttpStatus.OK, "{\"name\":\"notify.messages\",\"messages\":")).queueStats("notify.messages"))
                .expectError(BrokerStatsUnavailableException.class)
                .verify();
    }
}
