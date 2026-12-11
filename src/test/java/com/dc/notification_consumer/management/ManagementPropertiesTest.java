package com.dc.notification_consumer.management;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class ManagementPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ManagementConfig.class)
            .withPropertyValues(
                    "notification.management.url=http://localhost:15672",
                    "notification.management.username=guest",
                    "notification.management.password=secreto");

    @Test
    void bindsValidProperties() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ManagementProperties.class))
                    .isEqualTo(new ManagementProperties(URI.create("http://localhost:15672"), "guest", "secreto"));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"url", "username", "password"})
    void failsWhenAPropertyIsBlank(String property) {
        runner.withPropertyValues("notification.management." + property + "=")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("notification.management"));
    }

    @Test
    void toStringDoesNotExposeThePassword() {
        assertThat(new ManagementProperties(URI.create("http://localhost:15672"), "guest", "secreto"))
                .hasToString("ManagementProperties[url=http://localhost:15672, username=guest]");
    }
}
