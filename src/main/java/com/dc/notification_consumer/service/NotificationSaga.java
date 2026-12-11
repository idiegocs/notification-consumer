package com.dc.notification_consumer.service;

import com.dc.notification_consumer.model.NotificationMessage;
import com.dc.notification_consumer.service.step.NotificationStep;
import com.dc.notification_consumer.service.step.NotificationStepException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Procesa cada notificación como una saga: ejecuta los pasos
 * ({@link NotificationStep}, ordenados por su {@code @Order}) uno detrás de
 * otro y termina cuando acaban todos, que es cuando el consumidor confirma el
 * mensaje. Si un paso falla, no se ejecutan los siguientes y el error
 * ({@link NotificationStepException}) indica qué paso ha fallado.
 * <p>
 * Cada paso deja en el log su resultado y su duración; el request id del
 * mensaje viaja en el contexto de Reactor.
 */
@Slf4j
@Service
public class NotificationSaga implements NotificationService {

    private final List<NotificationStep> steps;

    public NotificationSaga(List<NotificationStep> steps) {
        this.steps = List.copyOf(steps);
        log.info("Procesamiento de notificaciones con los pasos: {}", stepNames());
    }

    /** Nombres de los pasos en el orden en que se ejecutan. */
    public List<String> stepNames() {
        return steps.stream().map(NotificationStep::name).toList();
    }

    @Override
    public Mono<Void> handle(NotificationMessage message) {
        return Flux.fromIterable(steps)
                .concatMap(step -> run(step, message))
                .then();
    }

    private Mono<Void> run(NotificationStep step, NotificationMessage message) {
        return Mono.defer(() -> {
            long start = System.nanoTime();
            return step.execute(message)
                    .doOnSuccess(done -> log.info("Paso {} de la notificación {} completado en {} ms",
                            step.name(), message.safeId(), elapsedMillis(start)))
                    .onErrorMap(error -> {
                        log.error("Paso {} de la notificación {} ha fallado tras {} ms: {}",
                                step.name(), message.safeId(), elapsedMillis(start), error.getMessage());
                        return new NotificationStepException(step.name(), message.safeId(), error);
                    });
        });
    }

    private static long elapsedMillis(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }
}
