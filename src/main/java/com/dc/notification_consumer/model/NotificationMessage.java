package com.dc.notification_consumer.model;

import com.dc.notification_consumer.logging.RequestIdContext;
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

    /** Texto que sustituye a un {@code id} que no es seguro mostrar. */
    public static final String INVALID_ID = "(id no válido)";

    /**
     * El {@code id} si es un identificador seguro (1 a 64 caracteres de
     * [A-Za-z0-9._-]) y si no, {@value #INVALID_ID}. El {@code id} llega sin
     * validar en el cuerpo del mensaje: es lo que se debe usar en el log, en
     * excepciones y en cabeceras, para que un {@code id} con saltos de línea no
     * pueda falsificar líneas de log ni añadir cabeceras a un email.
     */
    public String safeId() {
        return RequestIdContext.isValid(id) ? id : INVALID_ID;
    }
}
