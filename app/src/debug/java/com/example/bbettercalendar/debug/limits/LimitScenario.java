package com.example.bbettercalendar.debug.limits;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.usage.UsageSource;

import java.util.ArrayList;
import java.util.List;

/** Escenario fijo de depuracion: reloj, reglas, uso y pausas (bloqueo por tramos, especificacion §6). */
final class LimitScenario {

    /** Una pausa ya en curso: ambito, el limite que la causo y hora de vuelta. */
    static final class Pause {
        final String target;
        final int minutes;
        final int periodHours;
        final long releaseAtMillis;

        Pause(String target, int minutes, int periodHours, long releaseAtMillis) {
            this.target = target;
            this.minutes = minutes;
            this.periodHours = periodHours;
            this.releaseAtMillis = releaseAtMillis;
        }
    }

    final String name;
    final LimitClock clock;
    final List<RuleSpec> rules = new ArrayList<>();
    final List<Pause> pauses = new ArrayList<>();
    final ScenarioUsageSource usage = new ScenarioUsageSource();

    LimitScenario(String name, LimitClock clock) {
        this.name = name;
        this.clock = clock;
    }

    UsageSource usage() {
        return usage;
    }
}
