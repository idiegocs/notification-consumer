package com.dc.notification_consumer.mapper;

import com.dc.notification_consumer.dto.ConsumptionStatsResponse;
import com.dc.notification_consumer.dto.ExchangeStatsResponse;
import com.dc.notification_consumer.dto.QueueStatsResponse;
import com.dc.notification_consumer.model.ConsumptionStats;
import com.dc.notification_consumer.model.ExchangeStats;
import com.dc.notification_consumer.model.QueueStats;
import org.springframework.stereotype.Component;

/**
 * Convierte el modelo de estadísticas en la respuesta de la API REST.
 */
@Component
public class ConsumptionStatsMapper {

    public ConsumptionStatsResponse toResponse(ConsumptionStats stats) {
        return new ConsumptionStatsResponse(toResponse(stats.exchange()), toResponse(stats.queue()),
                stats.collectedAt());
    }

    private static ExchangeStatsResponse toResponse(ExchangeStats stats) {
        return new ExchangeStatsResponse(stats.name(), stats.type(), stats.publishedIn(), stats.publishedOut(),
                stats.publishInRate(), stats.publishOutRate());
    }

    private static QueueStatsResponse toResponse(QueueStats stats) {
        return new QueueStatsResponse(stats.name(), stats.messages(), stats.messagesReady(),
                stats.messagesUnacknowledged(), stats.consumers(), stats.delivered(), stats.acknowledged(),
                stats.redelivered(), stats.deliverRate(), stats.ackRate());
    }
}
