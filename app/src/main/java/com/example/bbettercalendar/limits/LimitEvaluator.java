package com.example.bbettercalendar.limits;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Calcula el estado de limites y reglas en el instante del reloj, y la decision para una app
 * que combina su regla con la del movil. Java puro: la hora llega por {@link LimitClock} y el
 * uso por {@link Usage}.
 */
public final class LimitEvaluator {

    /** Margen (minutos) que separa CON_MARGEN de ULTIMOS: faltan 5 o menos. */
    public static final int LAST_MINUTES = 5;

    /** Fuente de uso de un ambito: milisegundos en primer plano entre dos instantes. */
    public interface Usage {
        long foregroundMillis(long fromMillis, long toMillis);
    }

    /** Quien causa la pausa. */
    public enum Source { NONE, APP, PHONE }

    /** Decision para una app: si esta en pausa, por que regla y cuando vuelve. */
    public static final class Decision {
        private final Source source;
        private final RuleState cause;

        Decision(Source source, RuleState cause) {
            this.source = source;
            this.cause = cause;
        }

        public boolean isPaused() {
            return source != Source.NONE;
        }

        public Source source() {
            return source;
        }

        /** Estado de la regla que causa la pausa, o null. */
        public RuleState cause() {
            return cause;
        }

        /** Limite que causa la pausa (el que vuelve mas tarde dentro de la regla), o null. */
        public LimitState limit() {
            return cause == null ? null : cause.pausingLimit();
        }

        public long releaseAtMillis() {
            return cause == null ? 0L : cause.releaseAtMillis();
        }
    }

    private final LimitClock clock;

    public LimitEvaluator(LimitClock clock) {
        this.clock = clock;
    }

    /** True si la regla cuenta y pausa ahora: encendida, dia incluido y dentro del horario. */
    public boolean isActiveNow(RuleSpec rule) {
        if (!rule.enabled()) return false;
        ZoneId zone = clock.zone();
        ZonedDateTime z = Instant.ofEpochMilli(clock.nowMillis()).atZone(zone);
        if (!rule.coversDay(z.getDayOfWeek())) return false;
        int minute = z.getHour() * 60 + z.getMinute();
        return minute >= rule.startMinute() && minute < rule.endMinute();
    }

    /**
     * Una pausa guardada sigue valiendo mientras la regla que la causo la siga pidiendo: encendida, en su
     * dia y horario, y con un limite de ese periodo igual o mas estricto. Si se quita la regla, se apaga o
     * se sube el limite, la pausa acaba y manda el uso real.
     */
    public boolean holdsPause(RuleSpec rule, int pausedMinutes, int pausedPeriodHours) {
        if (rule == null || !isActiveNow(rule)) return false;
        for (LimitSpec l : rule.limits()) {
            if (l.periodHours() == pausedPeriodHours && l.minutes() <= pausedMinutes) return true;
        }
        return false;
    }

    /** Estado de cada limite de la regla ahora. */
    public RuleState evaluate(RuleSpec rule, Usage usage) {
        boolean active = isActiveNow(rule);
        List<LimitState> states = new ArrayList<>();
        for (LimitSpec limit : rule.limits()) {
            states.add(evaluateLimit(rule, limit, usage, active));
        }
        return new RuleState(rule, states);
    }

    private LimitState evaluateLimit(RuleSpec rule, LimitSpec limit, Usage usage, boolean active) {
        long now = clock.nowMillis();
        ZoneId zone = clock.zone();
        Tramo tramo = Tramo.containing(now, zone, limit.periodHours());
        if (!rule.enabled()) {
            return new LimitState(limit, tramo, 0L, LimitState.Status.INACTIVO);
        }
        long used = usedInWindow(rule, tramo, usage, now, zone);
        if (!active) {
            return new LimitState(limit, tramo, used, LimitState.Status.INACTIVO);
        }
        long limitMillis = limit.minutes() * 60_000L;
        LimitState.Status status;
        if (used >= limitMillis) {
            status = LimitState.Status.AGOTADO;
        } else if (limitMillis - used <= LAST_MINUTES * 60_000L) {
            status = LimitState.Status.ULTIMOS;
        } else {
            status = LimitState.Status.CON_MARGEN;
        }
        return new LimitState(limit, tramo, used, status, releaseAt(rule, tramo, zone));
    }

    /** Vuelta de un limite agotado: fin del tramo recortado al fin del horario de la regla. */
    private static long releaseAt(RuleSpec rule, Tramo tramo, ZoneId zone) {
        LocalDate day = Instant.ofEpochMilli(tramo.startMillis()).atZone(zone).toLocalDate();
        return Math.min(tramo.endMillis(), minuteOfDayToMillis(day, rule.endMinute(), zone));
    }

    /** Uso del tramo recortado a dias y horario de la regla (P-05: lo de fuera no cuenta). */
    private static long usedInWindow(RuleSpec rule, Tramo tramo, Usage usage, long now, ZoneId zone) {
        LocalDate day = Instant.ofEpochMilli(tramo.startMillis()).atZone(zone).toLocalDate();
        if (!rule.coversDay(day.getDayOfWeek())) return 0L;
        long from = Math.max(tramo.startMillis(), minuteOfDayToMillis(day, rule.startMinute(), zone));
        long to = Math.min(Math.min(tramo.endMillis(), now),
                minuteOfDayToMillis(day, rule.endMinute(), zone));
        if (from >= to) return 0L;
        return Math.max(0L, usage.foregroundMillis(from, to));
    }

    private static long minuteOfDayToMillis(LocalDate day, int minute, ZoneId zone) {
        return day.atStartOfDay().plusMinutes(minute).atZone(zone).toInstant().toEpochMilli();
    }

    /**
     * Decision para una app: combina la regla de la app y la del movil (cualquiera puede ser null).
     * Si las dos piden pausa gana la que vuelve mas tarde (P-04); con empate, la de la app.
     */
    public static Decision decide(RuleState app, RuleState phone) {
        boolean appPaused = app != null && app.isPaused();
        boolean phonePaused = phone != null && phone.isPaused();
        if (appPaused && phonePaused) {
            return phone.releaseAtMillis() > app.releaseAtMillis()
                    ? new Decision(Source.PHONE, phone)
                    : new Decision(Source.APP, app);
        }
        if (appPaused) return new Decision(Source.APP, app);
        if (phonePaused) return new Decision(Source.PHONE, phone);
        return new Decision(Source.NONE, null);
    }

    /** Evalua ambas reglas y decide. */
    public Decision decide(RuleSpec appRule, Usage appUsage, RuleSpec phoneRule, Usage phoneUsage) {
        RuleState a = appRule == null ? null : evaluate(appRule, appUsage);
        RuleState p = phoneRule == null ? null : evaluate(phoneRule, phoneUsage);
        return decide(a, p);
    }
}
