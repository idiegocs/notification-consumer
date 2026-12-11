package com.dc.notification_consumer.messaging.rabbit;

import com.dc.notification_consumer.config.MessagingProperties;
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

/**
 * Consume la cola de notificaciones con Reactor RabbitMQ y confirmación manual.
 * <p>
 * Al arrancar declara la topología (AmqpAdmin, un RabbitAdmin) y se suscribe a la cola. Cada
 * mensaje se convierte a {@link NotificationMessage} ({@link NotificationMessageConverter}), se pasa al
 * {@link NotificationService} y, cuando este termina, se confirma (ACK) al
 * broker. Los mensajes se procesan de uno en uno (concatMap) con un prefetch
 * de {@value #PREFETCH}. Mientras se procesa un mensaje, su message-id es el
 * request id del log.
 */
@Slf4j
@Component
public class ReactiveNotificationConsumer implements SmartLifecycle {

    static final int PREFETCH = 10;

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

    /** Declara la topología y consume la cola; cada mensaje se procesa y confirma antes del siguiente. */
    Flux<Void> consume() {
        return Mono.fromRunnable(amqpAdmin::initialize)
                .subscribeOn(Schedulers.boundedElastic())
                .thenMany(Flux.defer(this::deliveries))
                .concatMap(this::process);
    }

    private Flux<AcknowledgableDelivery> deliveries() {
        Receiver receiver = receiverFactory.create();
        log.info("Consumiendo de la cola {} (prefetch {})", properties.queue(), PREFETCH);
        return receiver.consumeManualAck(properties.queue(), new ConsumeOptions().qos(PREFETCH))
                .doFinally(signal -> receiver.close());
    }

    private Mono<Void> process(AcknowledgableDelivery delivery) {
        String requestId = RequestIdContext.validOrNew(messageId(delivery));
        return Mono.defer(() -> {
                    NotificationMessage message = converter.convert(delivery.getBody());
                    return notificationService.handle(message).doOnSuccess(done -> ack(delivery, message.id()));
                })
                .contextWrite(context -> context.put(RequestIdContext.KEY, requestId));
    }

    private static void ack(AcknowledgableDelivery delivery, String id) {
        delivery.ack();
        log.info("ACK enviado al broker para el mensaje {}", id);
    }

    private static String messageId(AcknowledgableDelivery delivery) {
        AMQP.BasicProperties props = delivery.getProperties();
        return props == null ? null : props.getMessageId();
    }
}
