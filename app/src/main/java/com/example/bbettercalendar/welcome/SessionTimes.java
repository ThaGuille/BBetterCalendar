package com.example.bbettercalendar.welcome;

import java.util.Calendar;
import java.util.TimeZone;

/** Horas de la bienvenida, en minutos desde medianoche, y cuándo cae la siguiente sesión. Puro. */
public final class SessionTimes {

    public static final int MORNING = 9 * 60;
    public static final int AFTERNOON = 18 * 60;
    public static final int NIGHT = 21 * 60;

    public static final int STEP = 30;
    static final int FIRST = 6 * 60;
    static final int LAST = 23 * 60 + 30;
    /** Una cita dentro de menos de esto ya no es «hoy»: no da tiempo a nada. */
    static final long MIN_AHEAD_MILLIS = 5 * 60_000L;

    private SessionTimes() { }

    public static int clamp(int minutes) {
        return Math.max(FIRST, Math.min(LAST, minutes));
    }

    /** Hora elegida en el reloj. Las 00:00 en punto se guardan como «sin hora» y no avisarían: un minuto después. */
    public static int picked(int minutes) {
        return Math.max(1, minutes);
    }

    /** Mañana a esa hora. */
    public static long tomorrowAt(int minutes, long nowMillis, TimeZone zone) {
        return dayAt(1, minutes, nowMillis, zone);
    }

    /** La próxima vez que sea esa hora: hoy si aún falta, si no mañana. */
    public static long nextAt(int minutes, long nowMillis, TimeZone zone) {
        long today = dayAt(0, minutes, nowMillis, zone);
        return today - nowMillis >= MIN_AHEAD_MILLIS ? today : tomorrowAt(minutes, nowMillis, zone);
    }

    public static boolean isToday(long whenMillis, long nowMillis, TimeZone zone) {
        return dayAt(0, 0, whenMillis, zone) == dayAt(0, 0, nowMillis, zone);
    }

    private static long dayAt(int daysAhead, int minutes, long nowMillis, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(nowMillis);
        c.add(Calendar.DAY_OF_YEAR, daysAhead);
        c.set(Calendar.HOUR_OF_DAY, minutes / 60);
        c.set(Calendar.MINUTE, minutes % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
