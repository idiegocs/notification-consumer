package com.dc.notification_consumer.controller;

import com.dc.notification_consumer.dto.ConsumptionStatsResponse;
import com.dc.notification_consumer.mapper.ConsumptionStatsMapper;
import com.dc.notification_consumer.service.ConsumptionStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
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
@Tag(name = "Estadísticas", description = "Estadísticas de consumo del exchange y la cola de notificaciones")
public class StatsController {

    private final ConsumptionStatsService consumptionStatsService;
    private final ConsumptionStatsMapper consumptionStatsMapper;

    @GetMapping
    @Operation(
            summary = "Estadísticas de consumo",
            description = "Estadísticas del exchange y la cola configurados (por defecto notify.exchange y "
                    + "notify.messages), obtenidas en cada llamada de la API de management de RabbitMQ. "
                    + "Los contadores son los del broker: incluyen a todos los productores y consumidores "
                    + "(no solo a esta aplicación) y se reinician cuando el broker se reinicia.")
    @ApiResponse(responseCode = "200", description = "Estadísticas del exchange y la cola",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = ConsumptionStatsResponse.class)))
    @ApiResponse(responseCode = "404", description = "El exchange o la cola no existen en el broker",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503",
            description = "La API de management no responde, no es accesible o rechaza las credenciales",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    public Mono<ConsumptionStatsResponse> stats() {
        return consumptionStatsService.stats().map(consumptionStatsMapper::toResponse);
    }
}
