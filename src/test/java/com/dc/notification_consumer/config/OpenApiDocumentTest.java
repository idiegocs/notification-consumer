package com.dc.notification_consumer.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Documento OpenAPI de la aplicación completa, sin Docker (RabbitMQ en un
 * puerto cerrado: el documento no necesita el broker).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.rabbitmq.port=1")
@AutoConfigureWebTestClient
class OpenApiDocumentTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void documentHasTheServiceInfoAndTheComponentVersion() {
        String pomVersion = System.getProperty("project.version");
        assertThat(pomVersion).as("project.version (surefire)").isNotBlank();

        webTestClient.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.openapi").value(String.class, v -> assertThat(v).startsWith("3."))
                .jsonPath("$.info.title").isEqualTo("Notification Consumer API")
                .jsonPath("$.info.version").isEqualTo(pomVersion);
    }

    @Test
    void statsOperationDocumentsItsResponses() {
        String get = "$.paths['/api/v1/stats'].get";
        webTestClient.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath(get + ".summary").isEqualTo("Estadísticas de consumo")
                .jsonPath(get + ".responses['200'].content['application/json'].schema['$ref']")
                .isEqualTo("#/components/schemas/ConsumptionStatsResponse")
                .jsonPath(get + ".responses['404'].content['application/problem+json'].schema['$ref']")
                .isEqualTo("#/components/schemas/ProblemDetail")
                .jsonPath(get + ".responses['503'].content['application/problem+json'].schema['$ref']")
                .isEqualTo("#/components/schemas/ProblemDetail")
                .jsonPath("$.components.schemas.ConsumptionStatsResponse.properties.collectedAt").exists()
                .jsonPath("$.components.schemas.QueueStatsResponse.properties.messagesReady").exists();
    }

    @Test
    void swaggerUiIsServed() {
        webTestClient.get().uri("/swagger-ui.html").exchange()
                .expectStatus().is3xxRedirection()
                .expectHeader().location("/swagger-ui/index.html");

        webTestClient.get().uri("/swagger-ui/index.html").exchange()
                .expectStatus().isOk()
                .expectBody(String.class).value(html -> assertThat(html).contains("swagger-ui"));
    }

    @Test
    void statsOperationDocumentsTheOptionalRequestIdHeader() {
        webTestClient.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.paths['/api/v1/stats'].get.parameters[?(@.name == 'X-Request-Id')].in")
                .isEqualTo("header")
                .jsonPath("$.paths['/api/v1/stats'].get.parameters[?(@.name == 'X-Request-Id')].required")
                .isEqualTo(false);
    }
}
