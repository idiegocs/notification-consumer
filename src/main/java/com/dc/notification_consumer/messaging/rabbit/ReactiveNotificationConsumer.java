package com.dc.notification_consumer.messaging.rabbit;

import com.dc.notification_consumer.logging.RequestIdContext;
import com.dc.notification_consumer.messaging.InboundMessage;
import com.dc.notification_consumer.messaging.MessagingProperties;
import com.dc.notification_consumer.messaging.NotificationHandler;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * Consume la cola de notificaciones con Reactor RabbitMQ y confirmación manual.
 * <p>
 * Al arrancar declara la topología (AmqpAdmin, un RabbitAdmin) y se suscribe a la cola. Cada
 * mensaje se convierte a {@link InboundMessage}, se pasa al
 * {@link NotificationHandler} y, cuando este termina, se confirma (ACK) al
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
    private final JsonMapper jsonMapper;
    private final NotificationHandler handler;

    private volatile Disposable subscription;

    public ReactiveNotificationConsumer(ReceiverFactory receiverFactory, AmqpAdmin amqpAdmin,
                                        MessagingProperties properties, JsonMapper jsonMapper,
                                        NotificationHandler handler) {
        this.receiverFactory = receiverFactory;
        this.amqpAdmin = amqpAdmin;
        this.properties = properties;
        this.jsonMapper = jsonMapper;
        this.handler = handler;
        RequestIdContext.install();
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
                    InboundMessage message = jsonMapper.readValue(delivery.getBody(), InboundMessage.class);
                    return handler.handle(message).doOnSuccess(done -> ack(delivery, message.id()));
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
