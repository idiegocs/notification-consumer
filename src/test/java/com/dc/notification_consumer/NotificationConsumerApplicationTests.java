package com.dc.notification_consumer;

import com.dc.notification_consumer.messaging.rabbit.ReactiveNotificationConsumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Comprueba que el contexto arranca sin Docker ni broker. RabbitMQ apunta a un
 * puerto cerrado para no conectar nunca con el broker de desarrollo
 * (localhost:5672), cuyo consumo se llevaría los mensajes reales.
 */
@SpringBootTest(properties = "spring.rabbitmq.port=1")
@ExtendWith(OutputCaptureExtension.class)
class NotificationConsumerApplicationTests {

	@Autowired
	private ReactiveNotificationConsumer consumer;

	@Test
	void startsWithoutBrokerAndKeepsRetryingTheConnection(CapturedOutput output) {
		assertThat(consumer.isRunning()).isTrue();

		await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(output.getOut())
				.contains("No se puede consumir de la cola notify.messages")
				.contains("reintento 1"));
	}

}
