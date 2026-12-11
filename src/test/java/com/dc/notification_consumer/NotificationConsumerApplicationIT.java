package com.dc.notification_consumer;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Comprueba que el contexto arranca conectado a un RabbitMQ real y desechable
 * (Testcontainers). Se ejecuta solo con ./mvnw verify.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class NotificationConsumerApplicationIT {

	@Test
	void contextLoads() {
	}

}
