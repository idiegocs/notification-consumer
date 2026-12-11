package com.dc.notification_consumer.logging;

import io.micrometer.context.ContextRegistry;
import org.slf4j.MDC;
import reactor.core.publisher.Hooks;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Request id de una petición HTTP o de un mensaje consumido.
 * <p>
 * Se guarda en el contexto de Reactor con la clave {@link #KEY}. Con
 * {@link #install()}, Reactor lo copia al MDC de SLF4J en cada operador, así
 * que aparece en el log ({@code %X{requestId}} en log4j2.xml) aunque la cadena
 * cambie de hilo, y se retira al terminar.
 */
public final class RequestIdContext {

    /** Clave en el contexto de Reactor y en el MDC. */
    public static final String KEY = "requestId";

    /** Cabecera HTTP con la que llega y se devuelve. */
    public static final String HEADER = "X-Request-Id";

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private static volatile boolean installed;

    private RequestIdContext() {
    }

    /**
     * Enlaza la clave {@link #KEY} del contexto de Reactor con el MDC y activa la
     * propagación automática de contexto. Se puede llamar varias veces.
     */
    public static synchronized void install() {
        if (installed) {
            return;
        }
        ContextRegistry.getInstance().registerThreadLocalAccessor(KEY,
                () -> MDC.get(KEY),
                value -> MDC.put(KEY, value),
                () -> MDC.remove(KEY));
        Hooks.enableAutomaticContextPropagation();
        installed = true;
    }

    /** Si el valor es un identificador seguro: 1 a 64 caracteres de [A-Za-z0-9._-]. */
    public static boolean isValid(String candidate) {
        return candidate != null && VALID.matcher(candidate).matches();
    }

    /** El valor recibido si es válido (1 a 64 caracteres de [A-Za-z0-9._-]); si no, un UUID nuevo. */
    public static String validOrNew(String candidate) {
        return isValid(candidate) ? candidate : UUID.randomUUID().toString();
    }
}
