package com.dc.notification_consumer.messaging.rabbit;

import com.dc.notification_consumer.config.MessagingProperties;
import com.dc.notification_consumer.exception.InvalidNotificationMessageException;
import com.dc.notification_consumer.logging.RequestIdContext;
import com.dc.notification_consumer.messaging.NotificationMessageConverter;
import com.dc.notification_consumer.model.NotificationMessage;
import com.dc.notification_consumer.service.NotificationService;
import com.rabbitmq.client.AMQP;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.rabbitmq.AcknowledgableDelivery;
import reactor.rabbitmq.ConsumeOptions;
import reactor.rabbitmq.Receiver;
import reactor.util.retry.Retry;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Consume la cola de notificaciones con Reactor RabbitMQ y confirmación manual.
 * <p>
 * Al arrancar declara la topología (AmqpAdmin, un RabbitAdmin) y se suscribe a la cola. Cada
 * mensaje se convierte a {@link NotificationMessage} ({@link NotificationMessageConverter}), se pasa al
 * {@link NotificationService} y, cuando este termina, se confirma (ACK) al
 * broker. Los mensajes se procesan de uno en uno (concatMap) con un prefetch
 * de {@value #PREFETCH}. Mientras se procesa un mensaje, su message-id es el
 * request id del log. Un mensaje inválido o un error al procesarlo no detiene
 * el consumo (ver {@link #process}).
 */
@Slf4j
@Component
public class ReactiveNotificationConsumer implements SmartLifecycle {

    static final int PREFETCH = 10;
    static final int MAX_LOGGED_BODY = 500;
    static final Duration RETRY_FIRST_BACKOFF = Duration.ofSeconds(1);
    static final Duration RETRY_MAX_BACKOFF = Duration.ofSeconds(30);

    private final ReceiverFactory receiverFactory;
    private final AmqpAdmin amqpAdmin;
    private final MessagingProperties properties;
    private final NotificationMessageConverter converter;
    private final NotificationService notificationService;

    private volatile Disposable subscription;

    public ReactiveNotificationConsumer(ReceiverFactory receiverFactory, AmqpAdmin amqpAdmin,
                                        MessagingProperties properties, NotificationMessageConverter converter,
                                        NotificationService notificationService) {
        this.receiverFactory = receiverFactory;
        this.amqpAdmin = amqpAdmin;
        this.properties = properties;
        this.converter = converter;
        this.notificationService = notificationService;
    }

    @Override
    public void start() {
        subscription = consume().subscribe(
                null,
                error -> log.error("El consumo de la cola {} se ha detenido: {}", properties.queue(), error.getMessage(), error));
    }

    @Override
    public void stop() {
        Disposable current = subscription;
        if (current != null) {
            current.dispose();
            log.info("Consumo de la cola {} detenido", properties.queue());
        }
        subscription = null;
    }

    @Override
    public boolean isRunning() {
        Disposable current = subscription;
        return current != null && !current.isDisposed();
    }

    /**
     * Declara la topología y consume la cola; cada mensaje se procesa y confirma
     * antes del siguiente. Si el broker no está disponible (al arrancar o
     * después), se reintenta todo con espera creciente de {@code RETRY_FIRST_BACKOFF}
     * hasta {@code RETRY_MAX_BACKOFF}, sin límite de intentos; la espera vuelve
     * a empezar en cuanto se recibe un mensaje.
     */
    Flux<Void> consume() {
        return Mono.fromRunnable(amqpAdmin::initialize)
                .subscribeOn(Schedulers.boundedElastic())
                .thenMany(Flux.defer(this::deliveries))
                .concatMap(this::process)
                .retryWhen(Retry.backoff(Long.MAX_VALUE, RETRY_FIRST_BACKOFF)
                        .maxBackoff(RETRY_MAX_BACKOFF)
                        .transientErrors(true)
                        .doBeforeRetry(signal -> log.warn(
                                "No se puede consumir de la cola {} ({}); reintento {}",
                                properties.queue(), describe(signal.failure()), signal.totalRetriesInARow() + 1)));
    }

    private static String describe(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String message = String.valueOf(error.getMessage());
        String causeMessage = cause.getClass().getSimpleName() + ": " + cause.getMessage();
        return cause == error || message.contains(String.valueOf(cause.getMessage()))
                ? message : message + " <- " + causeMessage;
    }

    private Flux<AcknowledgableDelivery> deliveries() {
        Receiver receiver = receiverFactory.create();
        log.info("Consumiendo de la cola {} (prefetch {})", properties.queue(), PREFETCH);
        return receiver.consumeManualAck(properties.queue(), new ConsumeOptions().qos(PREFETCH))
                .doFinally(signal -> receiver.close());
    }

    /**
     * Procesa un mensaje y lo confirma. Los errores se resuelven aquí, por
     * mensaje, para no cortar el consumo: un cuerpo inválido se descarta
     * (nack sin reencolar) y un fallo del servicio devuelve el mensaje a la
     * cola (nack con reencolado) para no perderlo.
     */
    private Mono<Void> process(AcknowledgableDelivery delivery) {
        String messageId = messageId(delivery);
        String requestId = RequestIdContext.validOrNew(messageId);
        return Mono.defer(() -> {
                    NotificationMessage message = converter.convert(delivery.getBody());
                    return notificationService.handle(message).doOnSuccess(done -> ack(delivery, message.id()));
                })
                .onErrorResume(error -> Mono.fromRunnable(() -> {
                    if (error instanceof InvalidNotificationMessageException invalid) {
                        reject(delivery, messageId, invalid);
                    } else {
                        requeue(delivery, messageId, error);
                    }
                }))
                .contextWrite(context -> context.put(RequestIdContext.KEY, requestId));
    }

    private static void ack(AcknowledgableDelivery delivery, String id) {
        delivery.ack();
        log.info("ACK enviado al broker para el mensaje {}", id);
    }

    private static void reject(AcknowledgableDelivery delivery, String messageId,
                               InvalidNotificationMessageException error) {
        log.error("Mensaje {} descartado (no se reencola): {}. Cuerpo: {}",
                messageId, error.getMessage(), abbreviatedBody(delivery));
        delivery.nack(false);
    }

    private static void requeue(AcknowledgableDelivery delivery, String messageId, Throwable error) {
        log.error("Error al procesar el mensaje {}; se devuelve a la cola", messageId, error);
        delivery.nack(true);
    }

    static String abbreviatedBody(AcknowledgableDelivery delivery) {
        String body = new String(delivery.getBody(), StandardCharsets.UTF_8);
        return body.length() <= MAX_LOGGED_BODY ? body : body.substring(0, MAX_LOGGED_BODY) + "…";
    }

    private static String messageId(AcknowledgableDelivery delivery) {
        AMQP.BasicProperties props = delivery.getProperties();
        return props == null ? null : props.getMessageId();
    }
}
