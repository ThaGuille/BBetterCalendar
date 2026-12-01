package com.example.bbettercalendar.debug.limits;

import com.example.bbettercalendar.limits.LimitClock;

import java.time.ZoneId;

/** Reloj de depuracion con la hora fija de un escenario. */
final class FixedLimitClock implements LimitClock {
    private final long now;
    private final ZoneId zone;

    FixedLimitClock(long now, ZoneId zone) {
        this.now = now;
        this.zone = zone;
    }

    @Override
    public long nowMillis() {
        return now;
    }

    @Override
    public ZoneId zone() {
        return zone;
    }
}
