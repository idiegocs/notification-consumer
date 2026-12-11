package com.dc.notification_consumer.mapper;

import com.dc.notification_consumer.dto.ConsumptionStatsResponse;
import com.dc.notification_consumer.dto.ExchangeStatsResponse;
import com.dc.notification_consumer.dto.QueueStatsResponse;
import com.dc.notification_consumer.model.ConsumptionStats;
import com.dc.notification_consumer.model.ExchangeStats;
import com.dc.notification_consumer.model.QueueStats;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class ConsumptionStatsMapperTest {

    private final ConsumptionStatsMapper mapper = new ConsumptionStatsMapper();

    @Test
    void mapsEveryFieldOfTheModelToTheResponse() {
        Instant collectedAt = Instant.parse("2026-12-11T16:00:00Z");
        ConsumptionStats stats = new ConsumptionStats(
                new ExchangeStats("notify.exchange", "direct", 5, 4, 1.5, 1.25),
                new QueueStats("notify.messages", 7, 5, 2, 1, 6, 3, 1, 0.5, 0.25),
                collectedAt);

        assertThat(mapper.toResponse(stats)).isEqualTo(new ConsumptionStatsResponse(
                new ExchangeStatsResponse("notify.exchange", "direct", 5, 4, 1.5, 1.25),
                new QueueStatsResponse("notify.messages", 7, 5, 2, 1, 6, 3, 1, 0.5, 0.25),
                collectedAt));
    }
}
