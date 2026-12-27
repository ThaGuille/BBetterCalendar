package com.example.bbettercalendar.ui.calendar.detail;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Decisiones puras de los textos de la hoja de detalle ({@link CalendarItemSheet}): si una tarea
 * tiene hora y en qué estado está su fecha límite. Sin Android, para probarlas en JVM.
 */
public final class CalendarItemTexts {

    public enum DueState { DONE, OVERDUE, TODAY, TOMORROW, LATER }

    private CalendarItemTexts() { }

    /** Una tarea a las 00:00 es una tarea sin hora (la convención de toda la app). */
    public static boolean hasTimeOfDay(long startMillis, TimeZone zone) {
        if (startMillis <= 0L) return false;
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(startMillis);
        return c.get(Calendar.HOUR_OF_DAY) != 0 || c.get(Calendar.MINUTE) != 0;
    }

    /** Días de calendario de hoy al día de la fecha límite (negativo si ya pasó). */
    public static int daysUntil(long deadlineMillis, long nowMillis, TimeZone zone) {
        Calendar due = startOfDay(deadlineMillis, zone);
        Calendar today = startOfDay(nowMillis, zone);
        // +12 h: un día de 23 o 25 horas (cambio de hora) no descuadra la división entera.
        long diff = due.getTimeInMillis() - today.getTimeInMillis() + 12L * 3_600_000L;
        return (int) Math.floorDiv(diff, 24L * 3_600_000L);
    }

    /** Vencida solo cuando su instante ya pasó: el mismo día sigue siendo «hoy». Hecha, ya no vence. */
    public static DueState dueState(boolean done, long deadlineMillis, long nowMillis, TimeZone zone) {
        if (done) return DueState.DONE;
        if (deadlineMillis < nowMillis) return DueState.OVERDUE;
        int days = daysUntil(deadlineMillis, nowMillis, zone);
        if (days <= 0) return DueState.TODAY;
        return days == 1 ? DueState.TOMORROW : DueState.LATER;
    }

    private static Calendar startOfDay(long millis, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(millis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }
}
