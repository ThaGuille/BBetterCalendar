package com.example.bbettercalendar.limits;

/**
 * Limite diario de una app tal como lo ven las pantallas actuales: el limite de 24 horas de su regla
 * y desde cuando rige la regla (createdAtMillis). Java puro.
 */
public final class DailyLimit {
    private final String target;
    private final int minutes;
    private final long sinceMillis;

    public DailyLimit(String target, int minutes, long sinceMillis) {
        this.target = target;
        this.minutes = minutes;
        this.sinceMillis = sinceMillis;
    }

    public String target() {
        return target;
    }

    public int minutes() {
        return minutes;
    }

    public long sinceMillis() {
        return sinceMillis;
    }
}
