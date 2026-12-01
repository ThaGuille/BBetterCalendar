package com.example.bbettercalendar.limits;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Estado de una regla: el de sus limites; en pausa si alguno esta agotado. */
public final class RuleState {
    private final RuleSpec rule;
    private final List<LimitState> limits;

    public RuleState(RuleSpec rule, List<LimitState> limits) {
        this.rule = rule;
        this.limits = Collections.unmodifiableList(new ArrayList<>(limits));
    }

    public RuleSpec rule() {
        return rule;
    }

    public List<LimitState> limits() {
        return limits;
    }

    /** El limite agotado que vuelve mas tarde, o null si no hay ninguno agotado. */
    public LimitState pausingLimit() {
        LimitState best = null;
        for (LimitState l : limits) {
            if (l.isExhausted() && (best == null || l.releaseAtMillis() > best.releaseAtMillis())) {
                best = l;
            }
        }
        return best;
    }

    public boolean isPaused() {
        return pausingLimit() != null;
    }

    /** Hora de vuelta: final mas tardio entre los tramos agotados; 0 si no esta en pausa. */
    public long releaseAtMillis() {
        LimitState p = pausingLimit();
        return p == null ? 0L : p.releaseAtMillis();
    }
}
