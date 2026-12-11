package com.dc.notification_consumer.logging;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Asigna un request id a cada petición HTTP: el de la cabecera
 * {@code X-Request-Id} si es válido o uno nuevo. Lo devuelve en la misma
 * cabecera de la respuesta y lo pone en el contexto de Reactor, de donde pasa
 * al MDC y al log de todo el procesamiento de la petición.
 * <p>
 * Es el primer filtro para que ningún log de la petición quede sin id.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdWebFilter implements WebFilter {

    public RequestIdWebFilter() {
        RequestIdContext.install();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String requestId = RequestIdContext.validOrNew(
                exchange.getRequest().getHeaders().getFirst(RequestIdContext.HEADER));
        exchange.getResponse().getHeaders().set(RequestIdContext.HEADER, requestId);
        return chain.filter(exchange)
                .contextWrite(context -> context.put(RequestIdContext.KEY, requestId));
    }
}
