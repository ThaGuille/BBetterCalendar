package com.example.bbettercalendar.blocking;

import com.example.bbettercalendar.limits.LimitEvaluator;

/**
 * Qué enseña la portada para una decisión (refs 08 y 09), sin Android: qué piezas se ven y con qué cifras.
 * Los textos los pone {@link BlockCover}.
 */
final class CoverContent {

    enum Kind { FOCUS, APP, PHONE }

    /** Tramo del límite agotado: de una hora, de varias o del día entero. */
    enum Span { HOUR, HOURS, DAY }

    final Kind kind;
    final Span span;
    final int periodHours;
    final int limitMinutes;
    /** Minutos del tramo y del día; el límite del día es 0 si no hay. */
    final int periodMinutes;
    final int todayMinutes;
    final int todayLimitMinutes;
    final int pausesToday;
    /** Hora de vuelta; en concentración, cuándo acaba (0 si no se sabe). */
    final long releaseAtMillis;
    /** Concentración: la única pausa ya está gastada. */
    final boolean pauseSpent;

    private CoverContent(Kind kind, BlockDecisionEngine.Decision d) {
        this.kind = kind;
        this.periodHours = d.periodHours;
        this.span = d.periodHours == 1 ? Span.HOUR : d.periodHours >= 24 ? Span.DAY : Span.HOURS;
        this.limitMinutes = d.limitMinutes;
        this.periodMinutes = d.tramoMinutes;
        this.todayMinutes = d.todayMinutes;
        // La pausa guarda el límite que la causó: si la regla se quitó después, el del día es ese.
        this.todayLimitMinutes = span == Span.DAY ? d.limitMinutes : d.dayLimitMinutes;
        // La pausa que se está viendo cuenta aunque empezara antes de medianoche.
        this.pausesToday = Math.max(1, d.pausesToday);
        this.releaseAtMillis = d.releaseAtMillis;
        this.pauseSpent = d.focusPauseSpent;
    }

    static CoverContent of(BlockDecisionEngine.Decision d) {
        if (d.focusMode) return new CoverContent(Kind.FOCUS, d);
        return new CoverContent(d.scope == LimitEvaluator.Source.PHONE ? Kind.PHONE : Kind.APP, d);
    }

    boolean showsFigures() {
        return kind != Kind.FOCUS;
    }

    /** Con el límite del día, «Hoy» ya dice lo mismo que el tramo. */
    boolean showsPeriodFigure() {
        return showsFigures() && span != Span.DAY;
    }

    /** Durante el escudo de enfoque ya hay un pomodoro en marcha. */
    boolean offersFocus() {
        return kind != Kind.FOCUS;
    }

    /** En concentración se vuelve a la sesión: ahí están el tiempo y la pausa de 5 minutos. */
    boolean offersBBetter() {
        return kind == Kind.FOCUS;
    }

    /** Un límite del día entero: lo de hoy se ha acabado, no es una espera de un rato. */
    boolean isWholeDay() {
        return kind != Kind.FOCUS && span == Span.DAY;
    }

    /** Con el móvil en pausa no hay app que cerrar: se sale a una de las que siguen abiertas (ref 09). */
    boolean offersClose() {
        return kind != Kind.PHONE;
    }

    boolean showsAllowedApps() {
        return kind == Kind.PHONE;
    }

    /** El icono y el nombre de la app sobran cuando lo que está en pausa es el móvil entero. */
    boolean showsApp() {
        return kind != Kind.PHONE;
    }
}
