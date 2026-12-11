package com.dc.notification_consumer.exception;

import com.dc.notification_consumer.management.BrokerResourceNotFoundException;
import com.dc.notification_consumer.management.BrokerStatsUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Traduce las excepciones de la API a respuestas {@code application/problem+json}.
 * Los detalles internos del broker (URL, usuario, causa) se quedan en el log
 * del adaptador; aquí solo se devuelve un texto apto para el cliente.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(BrokerResourceNotFoundException.class)
    ProblemDetail handleNotFound(BrokerResourceNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Recurso no encontrado en el broker");
        return problem;
    }

    @ExceptionHandler(BrokerStatsUnavailableException.class)
    ProblemDetail handleUnavailable(BrokerStatsUnavailableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Las estadísticas del broker no están disponibles en este momento");
        problem.setTitle("Estadísticas no disponibles");
        return problem;
    }
}
