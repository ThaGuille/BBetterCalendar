package com.example.bbettercalendar.blocking;

/**
 * El tiempo que enseña la portada del modo concentración, en minutos enteros, y cuándo hay que volver a
 * mirarla. Java puro. Sin segundos a propósito: un reloj corriendo hace la espera más larga (D-B05).
 */
final class CoverTime {

    static final long MINUTE_MILLIS = 60_000L;
    /** Ya se ha pasado la hora y la portada sigue: se vuelve a mirar pronto, sin bucle apretado. */
    static final long RETRY_MILLIS = 2_000L;
    /** Margen para caer justo después del cambio y no un instante antes. */
    private static final long SLACK_MILLIS = 50L;

    private CoverTime() { }

    /** Minutos que quedan, hacia arriba: 11:01 son 12. 0 si ya ha acabado. */
    static int minutesLeft(long nowMillis, long endsAtMillis) {
        long left = endsAtMillis - nowMillis;
        return left <= 0L ? 0 : (int) ((left + MINUTE_MILLIS - 1L) / MINUTE_MILLIS);
    }

    /** Concentración: hasta el próximo cambio de minuto (o hasta el final, en el último). */
    static long untilNextMinute(long nowMillis, long endsAtMillis) {
        long left = endsAtMillis - nowMillis;
        if (left <= 0L) return RETRY_MILLIS;
        return left - (minutesLeft(nowMillis, endsAtMillis) - 1L) * MINUTE_MILLIS + SLACK_MILLIS;
    }

    /** Límite agotado: hasta la hora de vuelta. */
    static long untilRelease(long nowMillis, long releaseAtMillis) {
        long left = releaseAtMillis - nowMillis;
        return left <= 0L ? RETRY_MILLIS : left + SLACK_MILLIS;
    }
}
