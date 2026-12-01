package com.example.bbettercalendar.limits;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Tramo: trozo del dia donde se cuentan los minutos de un limite. Empieza en un multiplo del
 * periodo desde las 00:00 locales y acaba al empezar el siguiente o a medianoche.
 * El intervalo es [startMillis, endMillis).
 */
public final class Tramo {

    /** Periodos validos en horas. */
    public static final int[] PERIODS = {1, 2, 3, 4, 6, 8, 12, 24};

    private final int periodHours;
    private final long startMillis;
    private final long endMillis;

    private Tramo(int periodHours, long startMillis, long endMillis) {
        this.periodHours = periodHours;
        this.startMillis = startMillis;
        this.endMillis = endMillis;
    }

    public static boolean isValidPeriod(int periodHours) {
        for (int p : PERIODS) {
            if (p == periodHours) return true;
        }
        return false;
    }

    /** Tramo del periodo que contiene el instante, segun la hora de pared de la zona. */
    public static Tramo containing(long instantMillis, ZoneId zone, int periodHours) {
        if (!isValidPeriod(periodHours)) {
            throw new IllegalArgumentException("Periodo no valido: " + periodHours);
        }
        ZonedDateTime z = Instant.ofEpochMilli(instantMillis).atZone(zone);
        LocalDate day = z.toLocalDate();
        int startHour = (z.getHour() / periodHours) * periodHours;
        long start = startHour == 0
                ? day.atStartOfDay(zone).toInstant().toEpochMilli()
                : day.atTime(startHour, 0).atZone(zone).toInstant().toEpochMilli();
        int nextHour = startHour + periodHours;
        long end = nextHour >= 24
                ? day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                : day.atTime(nextHour, 0).atZone(zone).toInstant().toEpochMilli();
        return new Tramo(periodHours, start, end);
    }

    public static Tramo containing(LimitClock clock, int periodHours) {
        return containing(clock.nowMillis(), clock.zone(), periodHours);
    }

    public int periodHours() {
        return periodHours;
    }

    public long startMillis() {
        return startMillis;
    }

    public long endMillis() {
        return endMillis;
    }

    public long durationMillis() {
        return endMillis - startMillis;
    }

    public boolean contains(long instantMillis) {
        return instantMillis >= startMillis && instantMillis < endMillis;
    }

    /** True si el tramo acaba a medianoche (es el ultimo del dia). */
    public boolean isLastOfDay(ZoneId zone) {
        ZonedDateTime e = Instant.ofEpochMilli(endMillis).atZone(zone);
        return e.getHour() == 0 && e.getMinute() == 0;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Tramo)) return false;
        Tramo t = (Tramo) o;
        return periodHours == t.periodHours && startMillis == t.startMillis && endMillis == t.endMillis;
    }

    @Override
    public int hashCode() {
        return (int) (startMillis ^ (startMillis >>> 32)) * 31 + periodHours;
    }
}
