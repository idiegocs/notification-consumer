package com.dc.notification_consumer.config;

import com.dc.notification_consumer.logging.RequestIdContext;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Configuration;

/**
 * Activa, una sola vez al crear el contexto, la propagación del request id del
 * contexto de Reactor al MDC ({@link RequestIdContext#install()}). Se hace
 * antes de que arranquen el servidor HTTP y el consumidor (ambos en la fase de
 * lifecycle, después de crear los beans).
 */
@Configuration(proxyBeanMethods = false)
public class RequestIdConfig implements InitializingBean {

    @Override
    public void afterPropertiesSet() {
        RequestIdContext.install();
    }
}
