package com.example.bbettercalendar.limits;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Los limites de una regla mientras se editan (pestaña Bloqueo y hoja de regla). Inmutable: cada toque
 * devuelve un borrador nuevo, siempre valido para {@link RuleValidator}. Conserva el orden en que se
 * editan aunque cambie el periodo, para que los bloques no salten de sitio. Java puro.
 */
public final class RuleDraft {

    /** Minutos por defecto de un limite de cada hora (D-B13). */
    public static final int APP_HOURLY_MINUTES = 20;
    public static final int PHONE_HOURLY_MINUTES = 30;
    /** Minutos por defecto del segundo limite, al dia (D-B13). */
    public static final int APP_DAILY_MINUTES = 60;
    public static final int PHONE_DAILY_MINUTES = 180;

    private static final int HOUR = 1;
    private static final int DAY = 24;

    private final boolean phone;
    private final List<LimitSpec> limits;

    public RuleDraft(boolean phone, List<LimitSpec> limits) {
        this.phone = phone;
        this.limits = Collections.unmodifiableList(new ArrayList<>(limits));
    }

    public static RuleDraft of(RuleSpec rule) {
        return new RuleDraft(rule.isPhone(), rule.limits());
    }

    /** Borrador de una regla nueva de app con un solo limite de cada hora. */
    public static RuleDraft hourly(int minutes) {
        return new RuleDraft(false, Collections.singletonList(new LimitSpec(minutes, HOUR)));
    }

    public List<LimitSpec> limits() {
        return limits;
    }

    public int size() {
        return limits.size();
    }

    public LimitSpec get(int index) {
        return limits.get(index);
    }

    // ---- minutos

    public RuleDraft stepMinutes(int index, boolean up) {
        LimitSpec l = limits.get(index);
        return with(index, new LimitSpec(up ? LimitSteps.nextMinutes(l.minutes(), l.periodHours())
                : LimitSteps.previousMinutes(l.minutes(), l.periodHours()), l.periodHours()));
    }

    /** Cifra escrita a mano: se ajusta al rango del tramo. */
    public RuleDraft setMinutes(int index, int minutes) {
        LimitSpec l = limits.get(index);
        return with(index, new LimitSpec(LimitSteps.clampMinutes(minutes, l.periodHours()), l.periodHours()));
    }

    public boolean canStepMinutes(int index, boolean up) {
        return !stepMinutes(index, up).get(index).equals(limits.get(index));
    }

    // ---- periodo

    /** Cambia el tramo saltando el del otro limite; los minutos se ajustan si no caben. */
    public RuleDraft stepPeriod(int index, boolean up) {
        LimitSpec l = limits.get(index);
        int other = otherPeriod(index);
        int period = up ? LimitSteps.nextPeriod(l.periodHours(), other)
                : LimitSteps.previousPeriod(l.periodHours(), other);
        return with(index, new LimitSpec(LimitSteps.clampMinutes(l.minutes(), period), period));
    }

    public boolean canStepPeriod(int index, boolean up) {
        return stepPeriod(index, up).get(index).periodHours() != limits.get(index).periodHours();
    }

    private int otherPeriod(int index) {
        for (int i = 0; i < limits.size(); i++) {
            if (i != index) return limits.get(i).periodHours();
        }
        return LimitSteps.NO_OTHER_PERIOD;
    }

    // ---- añadir y quitar

    public boolean canAdd() {
        return limits.size() < RuleValidator.MAX_LIMITS;
    }

    /** Suma el segundo limite por defecto: al dia o, si ya hay uno al dia, cada hora. */
    public RuleDraft add() {
        if (!canAdd()) return this;
        boolean hasDaily = false;
        for (LimitSpec l : limits) hasDaily |= l.periodHours() == DAY;
        List<LimitSpec> next = new ArrayList<>(limits);
        next.add(hasDaily
                ? new LimitSpec(phone ? PHONE_HOURLY_MINUTES : APP_HOURLY_MINUTES, HOUR)
                : new LimitSpec(phone ? PHONE_DAILY_MINUTES : APP_DAILY_MINUTES, DAY));
        return new RuleDraft(phone, next);
    }

    /** El ultimo limite no se quita (para eso se quita la regla). */
    public boolean canRemove() {
        return limits.size() > 1;
    }

    public RuleDraft remove(int index) {
        if (!canRemove()) return this;
        List<LimitSpec> next = new ArrayList<>(limits);
        next.remove(index);
        return new RuleDraft(phone, next);
    }

    /** El limite del tramo largo no permite mas que el del corto: se avisa, pero se deja guardar. */
    public boolean longLimitIsUseless() {
        return RuleValidator.validate(limits).warnings()
                .contains(RuleValidator.Warning.LONG_LIMIT_NOT_MORE_THAN_SHORT);
    }

    private RuleDraft with(int index, LimitSpec limit) {
        List<LimitSpec> next = new ArrayList<>(limits);
        next.set(index, limit);
        return new RuleDraft(phone, next);
    }
}
