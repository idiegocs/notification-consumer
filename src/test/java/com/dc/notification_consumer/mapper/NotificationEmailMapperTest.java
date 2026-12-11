package com.dc.notification_consumer.mapper;

import com.dc.notification_consumer.config.EmailSettings;
import com.dc.notification_consumer.model.EmailMessage;
import com.dc.notification_consumer.model.NotificationMessage;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationEmailMapperTest {

    private static final EmailSettings SETTINGS = new EmailSettings("avisos@example.com", "Notificaciones Pet",
            List.of("a@example.com", "b@example.com"), "[Pet]");

    private final NotificationEmailMapper mapper = new NotificationEmailMapper(SETTINGS);

    private static NotificationMessage message(String id, String description, String detailJson) {
        return new NotificationMessage(id, description,
                detailJson == null ? null : JsonMapper.builder().build().readTree(detailJson));
    }

    @Test
    void subjectIsThePrefixAndTheDescription() {
        assertThat(mapper.toEmail(message("a1", "Alta", "{\"petId\":7}")).subject()).isEqualTo("[Pet] Alta");
    }

    @Test
    void bodyHasIdDescriptionAndIndentedDetail() {
        String body = mapper.toEmail(message("a1", "Alta", "{\"petId\":7,\"nombre\":\"Toby\"}")).body();

        assertThat(body).contains("ID: a1")
                .contains("Descripción: Alta")
                .contains("{\n  \"petId\" : 7,\n  \"nombre\" : \"Toby\"\n}");
    }

    @Test
    void senderRecipientsAndNotificationIdHeader() {
        EmailMessage email = mapper.toEmail(message("a1", "Alta", null));

        assertThat(email.from()).isEqualTo("avisos@example.com");
        assertThat(email.fromName()).isEqualTo("Notificaciones Pet");
        assertThat(email.to()).containsExactly("a@example.com", "b@example.com");
        assertThat(email.headers()).containsEntry("X-Notification-Id", "a1");
    }

    @Test
    void withoutPrefixTheSubjectIsTheDescription() {
        NotificationEmailMapper withoutPrefix = new NotificationEmailMapper(
                new EmailSettings("avisos@example.com", "", List.of("a@example.com"), ""));

        assertThat(withoutPrefix.toEmail(message("a1", "Alta", null)).subject()).isEqualTo("Alta");
    }

    @Test
    void anUnsafeIdNeverBecomesAHeader() {
        // un id con CRLF añadiría cabeceras (Reply-To) al email
        EmailMessage email = mapper.toEmail(message("a1\r\nReply-To: atacante@example.com", "Alta", null));

        assertThat(email.headers()).isEmpty();
        assertThat(mapper.toEmail(message("x".repeat(65), "Alta", null)).headers()).as("demasiado largo").isEmpty();
        assertThat(mapper.toEmail(message("ñandú", "Alta", null)).headers()).as("no ASCII").isEmpty();
    }

    @Test
    void missingFieldsHaveReadableFallbacks() {
        EmailMessage email = mapper.toEmail(message(null, " ", "null"));

        assertThat(email.subject()).isEqualTo("[Pet] (sin descripción)");
        assertThat(email.body()).contains("ID: (sin id)").contains("(sin detalle)");
        assertThat(email.headers()).isEmpty();
    }
}
