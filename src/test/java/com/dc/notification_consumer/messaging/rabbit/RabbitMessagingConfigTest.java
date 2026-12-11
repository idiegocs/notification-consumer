package com.dc.notification_consumer.messaging.rabbit;

import com.dc.notification_consumer.messaging.MessagingProperties;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.core.Queue;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La topología debe ser idéntica a la que declara pet (RabbitMessagingConfig
 * de pet): cualquier diferencia hace que el broker rechace la declaración.
 */
class RabbitMessagingConfigTest {

    private final RabbitMessagingConfig config = new RabbitMessagingConfig();
    private final MessagingProperties properties =
            new MessagingProperties("notify.exchange", "notify.messages", "notify.message");

    @Test
    void exchangeIsDurableDirectWithoutArguments() {
        DirectExchange exchange = config.messagingExchange(properties);

        assertThat(exchange.getName()).isEqualTo("notify.exchange");
        assertThat(exchange.getType()).isEqualTo(ExchangeTypes.DIRECT);
        assertThat(exchange.isDurable()).isTrue();
        assertThat(exchange.isAutoDelete()).isFalse();
        assertThat(exchange.isInternal()).isFalse();
        assertThat(exchange.getArguments()).isEmpty();
    }

    @Test
    void queueIsDurableWithoutArguments() {
        Queue queue = config.messagingQueue(properties);

        assertThat(queue.getName()).isEqualTo("notify.messages");
        assertThat(queue.isDurable()).isTrue();
        assertThat(queue.isExclusive()).isFalse();
        assertThat(queue.isAutoDelete()).isFalse();
        assertThat(queue.getArguments()).isEmpty();
    }

    @Test
    void bindingLinksQueueToExchangeWithRoutingKey() {
        Binding binding = config.messagingBinding(
                config.messagingQueue(properties), config.messagingExchange(properties), properties);

        assertThat(binding.getDestination()).isEqualTo("notify.messages");
        assertThat(binding.getDestinationType()).isEqualTo(Binding.DestinationType.QUEUE);
        assertThat(binding.getExchange()).isEqualTo("notify.exchange");
        assertThat(binding.getRoutingKey()).isEqualTo("notify.message");
    }
}
