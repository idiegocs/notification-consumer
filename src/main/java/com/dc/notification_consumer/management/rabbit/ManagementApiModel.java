package com.dc.notification_consumer.management.rabbit;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Respuestas de la API HTTP de RabbitMQ Management (snake_case), con solo los
 * campos que se usan. Cualquier campo puede faltar: {@code message_stats} no
 * aparece hasta que hay actividad, y cada contador hasta que ocurre su evento.
 */
final class ManagementApiModel {

    private ManagementApiModel() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Exchange(
            String name,
            String type,
            @JsonProperty("message_stats") MessageStats messageStats
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Queue(
            String name,
            Long messages,
            @JsonProperty("messages_ready") Long messagesReady,
            @JsonProperty("messages_unacknowledged") Long messagesUnacknowledged,
            Integer consumers,
            @JsonProperty("message_stats") MessageStats messageStats
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MessageStats(
            @JsonProperty("publish_in") Long publishIn,
            @JsonProperty("publish_in_details") Rate publishInDetails,
            @JsonProperty("publish_out") Long publishOut,
            @JsonProperty("publish_out_details") Rate publishOutDetails,
            @JsonProperty("deliver_get") Long deliverGet,
            @JsonProperty("deliver_get_details") Rate deliverGetDetails,
            Long ack,
            @JsonProperty("ack_details") Rate ackDetails,
            Long redeliver
    ) {
        static final MessageStats EMPTY = new MessageStats(null, null, null, null, null, null, null, null, null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Rate(Double rate) {
    }

    static long count(Long value) {
        return value == null ? 0 : value;
    }

    static double rate(Rate details) {
        return details == null || details.rate() == null ? 0 : details.rate();
    }
}
