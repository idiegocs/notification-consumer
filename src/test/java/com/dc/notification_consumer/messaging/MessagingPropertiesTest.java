package com.dc.notification_consumer.messaging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class MessagingPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(MessagingConfig.class)
            .withPropertyValues(
                    "notification.messaging.exchange=notify.exchange",
                    "notification.messaging.queue=notify.messages",
                    "notification.messaging.routing-key=notify.message");

    @Test
    void bindsValidProperties() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(MessagingProperties.class))
                    .isEqualTo(new MessagingProperties("notify.exchange", "notify.messages", "notify.message"));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"exchange", "queue", "routing-key"})
    void failsWhenAPropertyIsBlank(String property) {
        runner.withPropertyValues("notification.messaging." + property + "= ")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("notification.messaging"));
    }
}
