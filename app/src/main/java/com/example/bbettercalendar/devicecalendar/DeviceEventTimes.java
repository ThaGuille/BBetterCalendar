package com.example.bbettercalendar.devicecalendar;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Conversion pura de los tiempos de una instancia de CalendarContract. Android guarda los eventos
 * de dia completo en medianoche UTC (fin exclusivo): leerlos tal cual los moveria de dia segun la
 * zona. Se reinterpretan como fechas y se llevan al inicio de ese dia en la zona local. El fin
 * sigue siendo exclusivo (inicio del dia local siguiente al ultimo dia).
 */
public final class DeviceEventTimes {

    private DeviceEventTimes() {}

    /** @return {beginMillis, endMillis} listos para pintar. Un evento con hora pasa sin cambios. */
    public static long[] toLocal(long beginMillis, long endMillis, boolean allDay, ZoneId zone) {
        if (!allDay) return new long[]{beginMillis, endMillis};
        LocalDate first = Instant.ofEpochMilli(beginMillis).atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate endExclusive = Instant.ofEpochMilli(endMillis).atZone(ZoneOffset.UTC).toLocalDate();
        if (!endExclusive.isAfter(first)) endExclusive = first.plusDays(1);
        return new long[]{
                first.atStartOfDay(zone).toInstant().toEpochMilli(),
                endExclusive.atStartOfDay(zone).toInstant().toEpochMilli()};
    }
}
