package com.example.bbettercalendar.limits;

/** Estado de un limite en un instante: uso en el tramo y situacion. */
public final class LimitState {

    public enum Status { CON_MARGEN, ULTIMOS, AGOTADO, INACTIVO }

    private final LimitSpec limit;
    private final Tramo tramo;
    private final long usedMillis;
    private final Status status;
    private final long releaseAtMillis;

    public LimitState(LimitSpec limit, Tramo tramo, long usedMillis, Status status) {
        this(limit, tramo, usedMillis, status, tramo.endMillis());
    }

    /** {@code releaseAtMillis}: hora de vuelta ya recortada al final del horario de la regla. */
    public LimitState(LimitSpec limit, Tramo tramo, long usedMillis, Status status,
                      long releaseAtMillis) {
        this.limit = limit;
        this.tramo = tramo;
        this.usedMillis = usedMillis;
        this.status = status;
        this.releaseAtMillis = Math.min(releaseAtMillis, tramo.endMillis());
    }

    public LimitSpec limit() {
        return limit;
    }

    public Tramo tramo() {
        return tramo;
    }

    public long usedMillis() {
        return usedMillis;
    }

    /** Minutos enteros usados en el tramo (solo dentro de dias y horario). */
    public int usedMinutes() {
        return (int) (usedMillis / 60_000L);
    }

    /** Milisegundos que faltan para agotar el limite (0 si agotado). */
    public long remainingMillis() {
        return Math.max(0L, limit.minutes() * 60_000L - usedMillis);
    }

    public Status status() {
        return status;
    }

    public boolean isExhausted() {
        return status == Status.AGOTADO;
    }

    /**
     * Instante en que vuelve la app si este limite esta agotado: el final del tramo, o el final
     * del horario de la regla ese dia si es anterior (P-05: fuera del horario no se cubre).
     */
    public long releaseAtMillis() {
        return releaseAtMillis;
    }
}
