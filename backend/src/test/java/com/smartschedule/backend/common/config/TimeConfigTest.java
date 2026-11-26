package com.smartschedule.backend.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TimeConfigTest {

    private final TimeConfig timeConfig = new TimeConfig();

    @Test
    void shouldProvideClockWithUtcZone() {
        Clock clock = timeConfig.clock();

        assertNotNull(clock);
        assertEquals(ZoneOffset.UTC, clock.getZone());
    }

    @Test
    void shouldExposeDefaultBusinessZoneAsSaoPaulo() {
        assertEquals(ZoneId.of("America/Sao_Paulo"), TimeConfig.DEFAULT_ZONE);
    }
}
