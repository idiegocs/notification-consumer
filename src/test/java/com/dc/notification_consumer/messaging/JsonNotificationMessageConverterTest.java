package com.dc.notification_consumer.messaging;

import com.dc.notification_consumer.exception.InvalidNotificationMessageException;
import com.dc.notification_consumer.model.NotificationMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonNotificationMessageConverterTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final JsonNotificationMessageConverter converter = new JsonNotificationMessageConverter(jsonMapper);

    private static byte[] utf8(String body) {
        return body.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void convertsThePetMessage() {
        NotificationMessage message = converter.convert(
                utf8("{\"id\":\"a1\",\"description\":\"Alta de mascota ñandú\",\"detail\":{\"petId\":7}}"));

        assertThat(message).isEqualTo(new NotificationMessage(
                "a1", "Alta de mascota ñandú", jsonMapper.readTree("{\"petId\":7}")));
    }

    @Test
    void ignoresUnknownFields() {
        NotificationMessage message = converter.convert(utf8("{\"id\":\"a2\",\"description\":\"x\",\"extra\":true}"));

        assertThat(message.id()).isEqualTo("a2");
        assertThat(message.detail()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"esto no es json", "{\"id\":", "[1,2]", "null", "", "\"texto\""})
    void rejectsBodiesThatAreNotANotification(String body) {
        assertThatThrownBy(() -> converter.convert(utf8(body)))
                .isInstanceOf(InvalidNotificationMessageException.class)
                .hasMessageStartingWith("El cuerpo del mensaje no es una notificación JSON válida");
    }
}
