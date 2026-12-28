package com.example.bbettercalendar.ui.screentime;

import androidx.annotation.Nullable;

import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;

import java.time.LocalDate;

// Estado plano de "Detalle por app" (u20, html 10). El ViewModel lo publica; el Fragment dibuja.
public final class AppDetailState {

    /** Dias de la vista Week / Month. */
    public static final int WEEK_DAYS = 7;
    public static final int MONTH_DAYS = 30;

    public final boolean usageAccess;
    public final boolean month;
    @Nullable public final RuleSpec rule; // regla de bloqueo de la app; null si no tiene
    public final long todayMillis;
    public final long avgMillis;         // media diaria del periodo mostrado
    public final boolean hasPrevious;    // hay media del periodo anterior con la que comparar
    public final int deltaPercent;       // (media - media anterior) / media anterior, en %
    public final LocalDate firstDay;     // dia del primer valor de dayMillis
    public final long[] dayMillis;       // un valor por dia del periodo, el ultimo = hoy

    public AppDetailState(boolean usageAccess, boolean month, @Nullable RuleSpec rule, long todayMillis,
                          long avgMillis, boolean hasPrevious, int deltaPercent,
                          LocalDate firstDay, long[] dayMillis) {
        this.usageAccess = usageAccess;
        this.month = month;
        this.rule = rule;
        this.todayMillis = todayMillis;
        this.avgMillis = avgMillis;
        this.hasPrevious = hasPrevious;
        this.deltaPercent = deltaPercent;
        this.firstDay = firstDay;
        this.dayMillis = dayMillis;
    }

    public boolean isLimited() {
        return rule != null && rule.enabled();
    }

    /** Minutos del limite de un dia entero, o 0: es el unico que se puede comparar con un dia de uso. */
    public int dailyLimitMinutes() {
        if (!isLimited()) return 0;
        for (LimitSpec l : rule.limits()) if (l.periodHours() >= 24) return l.minutes();
        return 0;
    }
}
