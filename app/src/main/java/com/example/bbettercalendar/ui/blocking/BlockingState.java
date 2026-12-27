package com.example.bbettercalendar.ui.blocking;

import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;

import java.util.List;

/**
 * Lo que pinta la pestaña Bloqueo, ya calculado (lo construye {@link BlockingStateBuilder}). Java puro: los
 * textos los pone {@link BlockingTexts}.
 */
public final class BlockingState {

    /** Que dice la derecha de una linea de limite (D-B05). */
    public enum Kind {
        /** «llevas 12 min». */
        USED,
        /** «quedan 4 min»: ultimos 5 minutos. */
        LEFT,
        /** Candado y «hasta las 17:00» o «hasta mañana». */
        PAUSED,
        /** «llevarías 18 min»: la regla esta apagada. */
        WOULD,
        /** Encendida, pero hoy o a esta hora no cuenta. */
        IDLE
    }

    /** Una linea de limite. */
    public static final class Line {
        public final LimitSpec limit;
        public final Kind kind;
        /** Minutos que acompañan al texto: usados, o los que quedan en {@link Kind#LEFT}. */
        public final int minutes;
        /** Parte del limite gastada, 0..1. */
        public final float progress;
        /** Hora de vuelta si esta en pausa. */
        public final long releaseAtMillis;

        Line(LimitSpec limit, Kind kind, int minutes, float progress, long releaseAtMillis) {
            this.limit = limit;
            this.kind = kind;
            this.minutes = minutes;
            this.progress = progress;
            this.releaseAtMillis = releaseAtMillis;
        }
    }

    /** La tarjeta «Todo el móvil» o una app con (o sin) regla. */
    public static final class Row {
        /** Paquete, o {@link RuleSpec#PHONE}. */
        public final String target;
        public final String label;
        /** Null si la app no tiene regla. */
        public final RuleSpec rule;
        public final List<Line> lines;
        public final int todayMinutes;
        /** Media diaria de los ultimos 7 dias, o -1 si no hay datos. */
        public final int averageMinutes;
        /** Hora de vuelta de la pausa en curso; 0 si no esta en pausa. */
        public final long pausedUntilMillis;

        Row(String target, String label, RuleSpec rule, List<Line> lines, int todayMinutes,
            int averageMinutes, long pausedUntilMillis) {
            this.target = target;
            this.label = label;
            this.rule = rule;
            this.lines = lines;
            this.todayMinutes = todayMinutes;
            this.averageMinutes = averageMinutes;
            this.pausedUntilMillis = pausedUntilMillis;
        }

        public boolean isPaused() {
            return pausedUntilMillis > 0L;
        }

        public boolean isEnabled() {
            return rule != null && rule.enabled();
        }
    }

    public final boolean usageAccess;
    public final Row phone;
    /** Apps con regla, en el orden en que se crearon. */
    public final List<Row> limited;
    /** El resto de apps con uso, de mas a menos uso hoy. */
    public final List<Row> others;

    BlockingState(boolean usageAccess, Row phone, List<Row> limited, List<Row> others) {
        this.usageAccess = usageAccess;
        this.phone = phone;
        this.limited = limited;
        this.others = others;
    }

    /** Alguna regla encendida: sin permisos no pausaria nada. */
    public boolean hasActiveRule() {
        if (phone.isEnabled()) return true;
        for (Row r : limited) {
            if (r.isEnabled()) return true;
        }
        return false;
    }

    public Row rowOf(String target) {
        if (phone.target.equals(target)) return phone;
        for (Row r : limited) if (r.target.equals(target)) return r;
        for (Row r : others) if (r.target.equals(target)) return r;
        return null;
    }
}
