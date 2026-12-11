package com.dc.notification_consumer.messaging.rabbit;

import com.dc.notification_consumer.config.MessagingProperties;
import com.dc.notification_consumer.logging.RequestIdContext;
import com.dc.notification_consumer.messaging.JsonNotificationMessageConverter;
import com.dc.notification_consumer.model.NotificationMessage;
import com.dc.notification_consumer.service.NotificationSaga;
import com.dc.notification_consumer.service.step.LogNotificationStep;
import com.dc.notification_consumer.service.NotificationService;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Envelope;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.rabbitmq.AcknowledgableDelivery;
import reactor.rabbitmq.ConsumeOptions;
import reactor.rabbitmq.Receiver;
import reactor.test.StepVerifier;
import reactor.test.publisher.PublisherProbe;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Consumidor sin broker: Receiver, entregas y RabbitAdmin simulados. Los
 * cuerpos y propiedades son los que publica pet (JSON UTF-8, message-id = id).
 */
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class ReactiveNotificationConsumerTest {

    private static final String PET_BODY = "{\"id\":\"a1\",\"description\":\"Alta\",\"detail\":{\"petId\":7}}";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final MessagingProperties properties =
            new MessagingProperties("notify.exchange", "notify.messages", "notify.message");

    @Mock
    private ReceiverFactory receiverFactory;
    @Mock
    private Receiver receiver;
    @Mock
    private AmqpAdmin amqpAdmin;
    @Mock
    private NotificationService notificationService;

    @BeforeAll
    static void installRequestIdPropagation() {
        // En la aplicación lo hace RequestIdConfig al arrancar
        RequestIdContext.install();
    }

    @BeforeEach
    void setUp() {
        lenient().when(receiverFactory.create()).thenReturn(receiver);
    }

    private ReactiveNotificationConsumer consumer(NotificationService notificationService) {
        return new ReactiveNotificationConsumer(receiverFactory, amqpAdmin, properties,
                new JsonNotificationMessageConverter(jsonMapper), notificationService);
    }

    /** Entregas seguidas de una cola abierta sin más mensajes (el consumo no termina). */
    private void deliver(AcknowledgableDelivery... deliveries) {
        when(receiver.consumeManualAck(eq("notify.messages"), any(ConsumeOptions.class)))
                .thenReturn(Flux.just(deliveries).concatWith(Flux.never()));
    }

    /**
     * Consume hasta que todas las entregas se han confirmado o rechazado y
     * cancela (el consumo no termina por sí solo).
     */
    private void consumeAll(ReactiveNotificationConsumer consumer, AcknowledgableDelivery... deliveries) {
        StepVerifier.create(consumer.consume())
                .expectSubscription()
                .then(() -> await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
                    verify(receiver).consumeManualAck(eq("notify.messages"), any(ConsumeOptions.class));
                    for (AcknowledgableDelivery delivery : deliveries) {
                        assertThat(settled(delivery)).as("mensaje confirmado o rechazado").isTrue();
                    }
                }))
                .thenCancel()
                .verify(Duration.ofSeconds(10));
    }

    private static boolean settled(AcknowledgableDelivery delivery) {
        return mockingDetails(delivery).getInvocations().stream()
                .anyMatch(invocation -> invocation.getMethod().getName().matches("ack|nack"));
    }

    static AcknowledgableDelivery delivery(String body, String messageId) {
        AcknowledgableDelivery delivery = mock(AcknowledgableDelivery.class);
        when(delivery.getBody()).thenReturn(body.getBytes(StandardCharsets.UTF_8));
        when(delivery.getProperties()).thenReturn(new AMQP.BasicProperties.Builder()
                .contentType("application/json").contentEncoding("UTF-8").messageId(messageId).build());
        return delivery;
    }

    @Test
    void passesThePetMessageToTheHandlerAndAcksIt() {
        when(notificationService.handle(any())).thenReturn(Mono.empty());
        AcknowledgableDelivery delivery = delivery(PET_BODY, "a1");
        deliver(delivery);

        consumeAll(consumer(notificationService), delivery);

        ArgumentCaptor<NotificationMessage> message = ArgumentCaptor.forClass(NotificationMessage.class);
        verify(notificationService).handle(message.capture());
        assertThat(message.getValue().id()).isEqualTo("a1");
        assertThat(message.getValue().description()).isEqualTo("Alta");
        assertThat(message.getValue().detail()).hasToString("{\"petId\":7}");
        verify(delivery).ack();
        verify(delivery, never()).nack(anyBoolean());
    }

    @Test
    void ignoresUnknownFields() {
        when(notificationService.handle(any())).thenReturn(Mono.empty());
        AcknowledgableDelivery delivery = delivery(
                "{\"id\":\"a2\",\"description\":\"Con extra\",\"detail\":{},\"extra\":true}", "a2");
        deliver(delivery);

        consumeAll(consumer(notificationService), delivery);

        verify(notificationService).handle(new NotificationMessage("a2", "Con extra", jsonMapper.readTree("{}")));
        verify(delivery).ack();
    }

    @Test
    void acksOnlyAfterTheHandlerCompletes() {
        PublisherProbe<Void> handling = PublisherProbe.empty();
        when(notificationService.handle(any())).thenReturn(handling.mono());
        AcknowledgableDelivery delivery = delivery(PET_BODY, "a1");
        deliver(delivery);

        consumeAll(consumer(notificationService), delivery);

        handling.assertWasSubscribed();
        InOrder order = inOrder(notificationService, delivery);
        order.verify(notificationService).handle(any());
        order.verify(delivery).ack();
    }

    @Test
    void logsTheMessageAndThenTheAckWithTheMessageIdAsRequestId(CapturedOutput output) {
        AcknowledgableDelivery delivery = delivery(PET_BODY, "a1");
        deliver(delivery);

        consumeAll(consumer(new NotificationSaga(List.of(new LogNotificationStep()))), delivery);

        String out = output.getOut();
        int received = out.indexOf("[a1] c.d.n.s.s.LogNotificationStep");
        int acked = out.indexOf("[a1] c.d.n.m.r.ReactiveNotificationConsumer");
        assertThat(received).as("línea del mensaje con request id").isNotNegative();
        assertThat(acked).as("línea del ACK con request id").isGreaterThan(received);
        assertThat(out).contains("Notificación recibida id=a1 description=Alta detail={\"petId\":7}")
                .contains("ACK enviado al broker para el mensaje a1");
    }

    @Test
    void invalidBodyIsLoggedAndDiscardedWithoutStoppingTheConsumption(CapturedOutput output) {
        when(notificationService.handle(any())).thenReturn(Mono.empty());
        AcknowledgableDelivery invalid = delivery("esto no es json", "bad-1");
        AcknowledgableDelivery valid = delivery(PET_BODY, "a1");
        deliver(invalid, valid);

        consumeAll(consumer(notificationService), invalid, valid);

        verify(invalid).nack(false);
        verify(invalid, never()).ack();
        verify(invalid, never()).nack(true);
        verify(valid).ack();
        verify(notificationService).handle(any());
        assertThat(output.getOut())
                .containsPattern("ERROR(\\u001B\\[[;\\d]*m)? \\[[^]]+] \\[bad-1] c\\.d\\.n\\.m\\.r\\.ReactiveNotificationConsumer:\\d+ - "
                        + "Mensaje bad-1 descartado \\(no se reencola\\)")
                .contains("Cuerpo: esto no es json");
    }

    @Test
    void handlerFailureRequeuesTheMessageWithoutStoppingTheConsumption(CapturedOutput output) {
        when(notificationService.handle(any()))
                .thenReturn(Mono.error(new IllegalStateException("fallo del servicio")))
                .thenReturn(Mono.empty());
        AcknowledgableDelivery failing = delivery(PET_BODY, "a1");
        AcknowledgableDelivery next = delivery(PET_BODY.replace("a1", "a2"), "a2");
        deliver(failing, next);

        consumeAll(consumer(notificationService), failing, next);

        verify(failing).nack(true);
        verify(failing, never()).ack();
        verify(next).ack();
        assertThat(output.getOut())
                .contains("[a1] c.d.n.m.r.ReactiveNotificationConsumer")
                .contains("Error al procesar el mensaje a1; se devuelve a la cola")
                .contains("java.lang.IllegalStateException: fallo del servicio");
    }

    @Test
    void logsAtMost500CharactersOfAnInvalidBody() {
        AcknowledgableDelivery longBody = mock(AcknowledgableDelivery.class);
        when(longBody.getBody()).thenReturn("x".repeat(600).getBytes(StandardCharsets.UTF_8));

        assertThat(ReactiveNotificationConsumer.abbreviatedBody(longBody)).isEqualTo("x".repeat(500) + "…");
    }

    @Test
    void retriesWithIncreasingBackoffUntilTheBrokerIsAvailable(CapturedOutput output) {
        when(notificationService.handle(any())).thenReturn(Mono.empty());
        AcknowledgableDelivery delivery = delivery(PET_BODY, "a1");
        when(receiver.consumeManualAck(eq("notify.messages"), any(ConsumeOptions.class)))
                .thenReturn(Flux.error(new IOException("Connection refused")))
                .thenReturn(Flux.error(new IOException("Connection refused")))
                .thenReturn(Flux.just(delivery).concatWith(Flux.never()));

        StepVerifier.withVirtualTime(() -> consumer(notificationService).consume())
                .expectSubscription()
                // 1er reintento tras ~1 s y 2º tras ~2 s (con jitter): a los 10 s ya ha consumido
                .thenAwait(Duration.ofSeconds(10))
                .thenCancel()
                .verify();

        verify(delivery).ack();
        verify(receiverFactory, times(3)).create();
        verify(receiver, times(3)).close();
        assertThat(output.getOut())
                .contains("No se puede consumir de la cola notify.messages (Connection refused); reintento 1")
                .contains("No se puede consumir de la cola notify.messages (Connection refused); reintento 2");
    }

    @Test
    void retriesWhenTheTopologyCannotBeDeclared() {
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .doNothing()
                .when(amqpAdmin).initialize();
        deliver();

        StepVerifier.withVirtualTime(() -> consumer(notificationService).consume())
                .expectSubscription()
                .thenAwait(Duration.ofSeconds(5))
                .thenCancel()
                .verify();

        verify(amqpAdmin, times(2)).initialize();
    }

    @Test
    void keepsRetryingWhileTheBrokerIsDown() {
        when(receiver.consumeManualAck(eq("notify.messages"), any(ConsumeOptions.class)))
                .thenReturn(Flux.error(new IOException("Connection refused")));

        StepVerifier.withVirtualTime(() -> consumer(notificationService).consume())
                .expectSubscription()
                .thenAwait(Duration.ofMinutes(10))
                .thenCancel()
                .verify();

        // Espera máxima de 30 s (+ jitter): en 10 minutos hay más de 15 intentos
        verify(receiverFactory, atLeast(15)).create();
    }

    @Test
    void reconnectsWhenTheBrokerClosesTheConsumptionAndResetsTheBackoff(CapturedOutput output) {
        when(notificationService.handle(any())).thenReturn(Mono.empty());
        AcknowledgableDelivery delivery = delivery(PET_BODY, "a1");
        when(receiver.consumeManualAck(eq("notify.messages"), any(ConsumeOptions.class)))
                .thenReturn(Flux.error(new IOException("Connection refused")))
                .thenReturn(Flux.error(new IOException("Connection refused")))
                // Entrega un mensaje y el broker cierra el consumo (p. ej. se borra la cola)
                .thenReturn(Flux.just(delivery))
                .thenReturn(Flux.never());

        StepVerifier.withVirtualTime(() -> consumer(notificationService).consume())
                .expectSubscription()
                .thenAwait(Duration.ofSeconds(20))
                .thenCancel()
                .verify();

        verify(delivery).ack();
        verify(receiverFactory, times(4)).create();
        // Tras procesar el mensaje la cuenta de reintentos vuelve a empezar
        assertThat(output.getOut())
                .contains("(Connection refused); reintento 2")
                .contains("(el broker ha cerrado el consumo de la cola notify.messages); reintento 1");
    }

    @Test
    void discardsAMessageThatFailsAgainOnRedelivery(CapturedOutput output) {
        when(notificationService.handle(any())).thenReturn(Mono.error(new IllegalStateException("fallo del servicio")));
        AcknowledgableDelivery redelivered = delivery(PET_BODY, "a1");
        when(redelivered.getEnvelope()).thenReturn(new Envelope(1L, true, "notify.exchange", "notify.message"));
        deliver(redelivered);

        consumeAll(consumer(notificationService), redelivered);

        verify(redelivered).nack(false);
        verify(redelivered, never()).nack(true);
        assertThat(output.getOut())
                .contains("Error al procesar el mensaje a1 en su reentrega; se descarta (no se reencola)");
    }

    @Test
    void logsTheValidatedRequestIdInsteadOfAnUnsafeMessageId(CapturedOutput output) {
        AcknowledgableDelivery forged = delivery("esto no es json", "x\nINFO falso");
        deliver(forged);

        consumeAll(consumer(notificationService), forged);

        verify(forged).nack(false);
        assertThat(output.getOut()).doesNotContain("INFO falso").contains("descartado (no se reencola)");
    }

    @Test
    void declaresTheTopologyBeforeConsuming() {
        deliver();

        consumeAll(consumer(notificationService));

        InOrder order = inOrder(amqpAdmin, receiver);
        order.verify(amqpAdmin).initialize();
        order.verify(receiver).consumeManualAck(eq("notify.messages"), any(ConsumeOptions.class));
    }

    @Test
    void stopCancelsTheConsumptionAndClosesTheReceiver() {
        PublisherProbe<AcknowledgableDelivery> deliveries = PublisherProbe.of(Flux.never());
        when(receiver.consumeManualAck(eq("notify.messages"), any(ConsumeOptions.class)))
                .thenReturn(deliveries.flux());
        ReactiveNotificationConsumer consumer = consumer(notificationService);

        consumer.start();
        await().atMost(Duration.ofSeconds(5)).until(deliveries::wasSubscribed);
        assertThat(consumer.isRunning()).isTrue();

        consumer.stop();

        deliveries.assertWasCancelled();
        verify(receiver).close();
        assertThat(consumer.isRunning()).isFalse();
    }
}
