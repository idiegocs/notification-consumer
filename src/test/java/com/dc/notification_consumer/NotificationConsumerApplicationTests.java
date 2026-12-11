package com.dc.notification_consumer;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Comprueba que el contexto arranca sin Docker ni broker. RabbitMQ apunta a un
 * puerto cerrado para no conectar nunca con el broker de desarrollo
 * (localhost:5672), cuyo consumo se llevaría los mensajes reales.
 */
@SpringBootTest(properties = "spring.rabbitmq.port=1")
class NotificationConsumerApplicationTests {

	@Test
	void contextLoads() {
	}

}
