package com.dc.notification_consumer.service;

import com.dc.notification_consumer.messaging.rabbit.ReactiveNotificationConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La aplicación completa (sin broker, con el email desactivado por la
 * configuración de tests) procesa las notificaciones con la saga, que solo
 * contiene el paso de registro en log.
 */
@SpringBootTest(properties = "spring.rabbitmq.port=1")
class NotificationSagaWiringTest {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private ReactiveNotificationConsumer consumer;

    @Test
    void theConsumerUsesTheSagaWithOnlyTheLogStepWhenEmailIsDisabled() {
        assertThat(notificationService).isInstanceOf(NotificationSaga.class);
        assertThat(ReflectionTestUtils.getField(consumer, "notificationService")).isSameAs(notificationService);
        assertThat(((NotificationSaga) notificationService).stepNames()).containsExactly("log");
    }
}
