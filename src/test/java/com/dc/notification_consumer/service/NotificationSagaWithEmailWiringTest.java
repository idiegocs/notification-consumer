package com.dc.notification_consumer.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Con el email activado, la saga ejecuta primero el log y después el email.
 * Al arrancar no se conecta con ningún servidor de correo (el health de mail
 * está desactivado), así que el SMTP de este test no existe.
 */
@SpringBootTest(properties = {
        "spring.rabbitmq.port=1",
        "notification.email.enabled=true",
        "spring.mail.host=127.0.0.1",
        "spring.mail.port=1",
        "spring.mail.username=",
        "spring.mail.password=",
        "notification.email.from=avisos@example.com",
        "notification.email.to=equipo@example.com"})
class NotificationSagaWithEmailWiringTest {

    @Autowired
    private NotificationSaga saga;

    @Test
    void theSagaRunsTheLogStepAndThenTheEmailStep() {
        assertThat(saga.stepNames()).containsExactly("log", "email");
    }
}
