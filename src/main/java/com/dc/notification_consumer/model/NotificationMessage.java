package com.dc.notification_consumer.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.JsonNode;

/**
 * Mensaje de notificación tal como lo publica el productor (pet):
 * {@code {"id": ..., "description": ..., "detail": {...}}}. Los campos que no
 * se conocen se ignoran, para que el productor pueda añadir otros sin romper
 * el consumo.
 *
 * @param id          identificador único del mensaje, asignado por el productor
 * @param description texto descriptivo
 * @param detail      objeto JSON libre con los datos del mensaje
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record NotificationMessage(String id, String description, JsonNode detail) {
}
