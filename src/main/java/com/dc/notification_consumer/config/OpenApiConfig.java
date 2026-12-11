package com.dc.notification_consumer.config;

import com.dc.notification_consumer.logging.RequestIdContext;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Documento OpenAPI (/v3/api-docs, Swagger UI en /swagger-ui.html). La versión
 * sale de BuildProperties (la del pom), igual que en /actuator/info y en pet.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI notificationConsumerOpenApi(ObjectProvider<BuildProperties> buildProperties) {
        BuildProperties build = buildProperties.getIfAvailable();
        String version = build != null ? build.getVersion() : "desconocida";
        return new OpenAPI().info(new Info()
                .title("Notification Consumer API")
                .description("Consumidor de las notificaciones que publica pet en RabbitMQ "
                        + "(notify.exchange / notify.messages) y estadísticas de consumo del broker.")
                .version(version));
    }

    /**
     * Documenta en todas las operaciones la cabecera opcional X-Request-Id
     * (RequestIdWebFilter), para verla y probarla desde Swagger UI.
     */
    @Bean
    OperationCustomizer requestIdHeader() {
        return (operation, handlerMethod) -> operation.addParametersItem(new HeaderParameter()
                .name(RequestIdContext.HEADER)
                .required(false)
                .description("Identificador de la petición para el log. Si falta o no es válido "
                        + "(1 a 64 caracteres de [A-Za-z0-9._-]) se genera un UUID. "
                        + "Se devuelve en la cabecera X-Request-Id de la respuesta.")
                .schema(new StringSchema().pattern("^[A-Za-z0-9._-]{1,64}$").example("mi-peticion-1")));
    }
}
