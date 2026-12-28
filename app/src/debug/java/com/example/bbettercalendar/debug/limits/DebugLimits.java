package com.example.bbettercalendar.debug.limits;

import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.RuleValidator;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.usage.UsageSources;

import java.time.ZoneId;

/**
 * Logica de los ganchos de depuracion de limites (la usa {@link DebugLimitsReceiver}). Solo toca los dos
 * puntos de sustitucion (reloj y fuente de uso) y el repositorio de reglas: nunca el motor ni el
 * servicio. Cada operacion devuelve la linea que el receptor escribe en logcat (etiqueta BBDebugLimits).
 */
public final class DebugLimits {

    private DebugLimits() {
    }

    /** Carga un escenario fijo, o "real" para volver al reloj y al uso reales. */
    public static String loadScenario(String name, LimitRulesRepository repo, ZoneId zone) {
        if (LimitScenarios.REAL.equals(name)) {
            LimitClocks.reset();
            UsageSources.reset();
            repo.clearPauses();
            return "scenario loaded: real";
        }
        LimitScenario s = LimitScenarios.byName(name, zone);
        if (s == null) return "scenario unknown: " + name;
        LimitClocks.override(s.clock);
        UsageSources.override(s.usage());
        for (RuleSpec existing : repo.getAll()) repo.delete(existing.target());
        repo.clearPauses();
        for (RuleSpec rule : s.rules) repo.save(rule, s.clock);
        for (LimitScenario.Pause p : s.pauses) {
            repo.recordPause(p.target, p.minutes, p.periodHours, s.clock.nowMillis(), p.releaseAtMillis);
        }
        return "scenario loaded: " + s.name;
    }

    /**
     * Crea (o reemplaza con un solo limite) la regla real de un ambito, o la quita.
     */
    public static String ruleCommand(String target, int minutes, int periodHours, boolean remove,
                              LimitRulesRepository repo) {
        if (target == null || target.isEmpty()) return "rule rejected: no target";
        String t = "phone".equals(target) ? RuleSpec.PHONE : target;
        if (remove) {
            repo.delete(t);
            return "rule removed: target=" + t;
        }
        RuleSpec rule = RuleSpec.of(t, new LimitSpec(minutes, periodHours));
        java.util.Set<RuleValidator.Error> errors = repo.saveAllowingShort(rule);
        if (!errors.isEmpty()) return "rule rejected: target=" + t + " errors=" + errors;
        return "rule saved: target=" + t + " minutes=" + minutes + " period=" + periodHours;
    }
}
