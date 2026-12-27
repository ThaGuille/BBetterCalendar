package com.example.bbettercalendar.limits;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Regla: ambito (target: un paquete o {@link #PHONE}) con sus limites, dias, horario y aviso previo.
 * daysMask: bit 0 = lunes ... bit 6 = domingo (127 = todos). El horario es [startMinute, endMinute)
 * dentro del dia (0..1440); 0-1440 = todo el dia.
 */
public final class RuleSpec {
    public static final String PHONE = "@phone";
    public static final int ALL_DAYS = 127;
    public static final int DEFAULT_WARN_MINUTES = 5;

    private final String target;
    private final boolean enabled;
    private final List<LimitSpec> limits;
    private final int daysMask;
    private final int startMinute;
    private final int endMinute;
    private final int warnBeforeMinutes;

    public RuleSpec(String target, boolean enabled, List<LimitSpec> limits, int daysMask,
                    int startMinute, int endMinute, int warnBeforeMinutes) {
        this.target = target;
        this.enabled = enabled;
        this.limits = Collections.unmodifiableList(new ArrayList<>(limits));
        this.daysMask = daysMask;
        this.startMinute = startMinute;
        this.endMinute = endMinute;
        this.warnBeforeMinutes = warnBeforeMinutes;
    }

    /** Regla activa todos los dias y todo el dia, con aviso de 5 minutos. */
    public static RuleSpec of(String target, LimitSpec... limits) {
        List<LimitSpec> l = new ArrayList<>();
        Collections.addAll(l, limits);
        return new RuleSpec(target, true, l, ALL_DAYS, 0, 1440, DEFAULT_WARN_MINUTES);
    }

    public RuleSpec withEnabled(boolean value) {
        return new RuleSpec(target, value, limits, daysMask, startMinute, endMinute, warnBeforeMinutes);
    }

    public RuleSpec withSchedule(int days, int start, int end) {
        return new RuleSpec(target, enabled, limits, days, start, end, warnBeforeMinutes);
    }

    public RuleSpec withLimits(List<LimitSpec> value) {
        return new RuleSpec(target, enabled, value, daysMask, startMinute, endMinute, warnBeforeMinutes);
    }

    public RuleSpec withWarnBefore(int minutes) {
        return new RuleSpec(target, enabled, limits, daysMask, startMinute, endMinute, minutes);
    }

    public String target() {
        return target;
    }

    public boolean isPhone() {
        return PHONE.equals(target);
    }

    public boolean enabled() {
        return enabled;
    }

    public List<LimitSpec> limits() {
        return limits;
    }

    public int daysMask() {
        return daysMask;
    }

    public int startMinute() {
        return startMinute;
    }

    public int endMinute() {
        return endMinute;
    }

    public int warnBeforeMinutes() {
        return warnBeforeMinutes;
    }

    public boolean coversDay(DayOfWeek day) {
        return (daysMask & (1 << (day.getValue() - 1))) != 0;
    }

    /** Igualdad por valor; el orden de los limites no cuenta. */
    @Override
    public boolean equals(Object o) {
        if (!(o instanceof RuleSpec)) return false;
        RuleSpec r = (RuleSpec) o;
        return target.equals(r.target) && enabled == r.enabled && daysMask == r.daysMask
                && startMinute == r.startMinute && endMinute == r.endMinute
                && warnBeforeMinutes == r.warnBeforeMinutes && limits.size() == r.limits.size()
                && limits.containsAll(r.limits);
    }

    @Override
    public int hashCode() {
        return target.hashCode() * 31 + limits.size();
    }
}
