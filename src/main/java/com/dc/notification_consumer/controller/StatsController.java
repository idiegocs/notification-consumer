package com.dc.notification_consumer.controller;

import com.dc.notification_consumer.dto.ConsumptionStatsResponse;
import com.dc.notification_consumer.service.ConsumptionStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * API REST de estadísticas de consumo.
 */
@RestController
@RequestMapping("/api/v1/stats")
@RequiredArgsConstructor
public class StatsController {

    private final ConsumptionStatsService consumptionStatsService;

    /**
     * Estadísticas del exchange y la cola configurados, obtenidas en cada
     * llamada de la API de management de RabbitMQ.
     * <p>
     * Los contadores son los del broker: incluyen a todos los productores y
     * consumidores de ese exchange y esa cola (no solo a esta aplicación) y se
     * reinician cuando el broker se reinicia.
     * <ul>
     *     <li>200: estadísticas.</li>
     *     <li>404 ({@code application/problem+json}): el exchange o la cola no existen en el broker.</li>
     *     <li>503 ({@code application/problem+json}): la API de management no responde, no es
     *     accesible o rechaza las credenciales.</li>
     * </ul>
     */
    @GetMapping
    public Mono<ConsumptionStatsResponse> stats() {
        return consumptionStatsService.stats();
    }
}
