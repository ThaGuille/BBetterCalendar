package com.example.bbettercalendar.debug.limits;

import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.Tramo;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

/**
 * Escenarios fijos de depuracion (P-06, §6 de la especificacion de bloqueo por tramos). Fecha y hora:
 * miercoles 2 de diciembre de 2026 a las 16:42 (16:53 en pausa-movil), hora local. A, B y C son las
 * tres primeras apps que siembra seed_progress_db.py.
 */
final class LimitScenarios {

    static final String A = "com.google.android.youtube";
    static final String B = "com.android.chrome";
    static final String C = "com.google.android.gm";
    static final String PHONE = RuleSpec.PHONE;

    static final String REAL = "real";
    static final List<String> NAMES = Arrays.asList(
            "reglas", "primer-dia", "ultimos-5", "pausa-dia", "pausa-movil");
    static final List<String> APPS = Arrays.asList(A, B, C);

    private static final long MIN = 60_000L;

    private LimitScenarios() {
    }

    /** Escenario por nombre, o null si no existe ("real" no es un escenario). */
    static LimitScenario byName(String name, ZoneId zone) {
        if (name == null) return null;
        switch (name) {
            case "reglas":
                return reglas(zone);
            case "primer-dia":
                return primerDia(zone);
            case "ultimos-5":
                return ultimos5(zone);
            case "pausa-dia":
                return pausaDia(zone);
            case "pausa-movil":
                return pausaMovil(zone);
            default:
                return null;
        }
    }

    private static long at(ZoneId zone, int hour, int minute) {
        return LocalDate.of(2026, 12, 2).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli();
    }

    private static LimitScenario start(String name, ZoneId zone, int hour, int minute) {
        return new LimitScenario(name, new FixedLimitClock(at(zone, hour, minute), zone));
    }

    /** Uso de un ambito: minutos de este tramo (la hora en curso, acabando ahora) y de hoy. */
    private static void usage(LimitScenario s, String scope, int tramoMinutes, int todayMinutes) {
        long now = s.clock.nowMillis();
        long hourStart = Tramo.containing(s.clock, 1).startMillis();
        s.usage.add(scope, now - tramoMinutes * MIN, now);
        s.usage.add(scope, hourStart - (todayMinutes - tramoMinutes) * MIN, hourStart);
    }

    private static LimitScenario reglas(ZoneId zone) {
        LimitScenario s = start("reglas", zone, 16, 42);
        s.rules.add(RuleSpec.of(PHONE, new LimitSpec(30, 1), new LimitSpec(180, 24)));
        s.rules.add(RuleSpec.of(A, new LimitSpec(20, 1), new LimitSpec(60, 24)));
        s.rules.add(RuleSpec.of(B, new LimitSpec(20, 1)));
        s.rules.add(RuleSpec.of(C, new LimitSpec(60, 24)));
        usage(s, PHONE, 18, 134);
        usage(s, A, 12, 41);
        usage(s, B, 20, 52);
        usage(s, C, 6, 21);
        s.pauses.add(new LimitScenario.Pause(B, 20, 1, at(zone, 17, 0)));
        return s;
    }

    private static LimitScenario primerDia(ZoneId zone) {
        LimitScenario s = start("primer-dia", zone, 16, 42);
        s.rules.add(RuleSpec.of(PHONE, new LimitSpec(30, 1)).withEnabled(false));
        usage(s, PHONE, 18, 134);
        usage(s, A, 0, 72);
        usage(s, B, 0, 52);
        usage(s, C, 0, 21);
        return s;
    }

    private static LimitScenario ultimos5(ZoneId zone) {
        LimitScenario s = start("ultimos-5", zone, 16, 42);
        s.rules.add(RuleSpec.of(A, new LimitSpec(20, 1)));
        usage(s, A, 16, 45);
        return s;
    }

    private static LimitScenario pausaDia(ZoneId zone) {
        LimitScenario s = start("pausa-dia", zone, 16, 42);
        s.rules.add(RuleSpec.of(A, new LimitSpec(20, 1), new LimitSpec(60, 24)));
        usage(s, A, 4, 60);
        long midnight = LocalDate.of(2026, 12, 3).atStartOfDay(zone).toInstant().toEpochMilli();
        s.pauses.add(new LimitScenario.Pause(A, 60, 24, midnight));
        return s;
    }

    private static LimitScenario pausaMovil(ZoneId zone) {
        LimitScenario s = start("pausa-movil", zone, 16, 53);
        s.rules.add(RuleSpec.of(PHONE, new LimitSpec(30, 1), new LimitSpec(180, 24)));
        usage(s, PHONE, 30, 146);
        s.pauses.add(new LimitScenario.Pause(PHONE, 30, 1, at(zone, 17, 0)));
        return s;
    }
}
