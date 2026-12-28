package com.example.bbettercalendar.usage.limits;

import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.usage.UsageSource;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Benchmark determinista de la alarma de limites: dias simulados con el {@link LimitWarnPlanner} real.
 * ANTES = alarma que despierta el movil, como mucho cada 5 min ({@code nextAlarmMillis(reglas)}).
 * DESPUES = la del plan del tick, sin despertar el movil (si vence dormido, corre al encenderse).
 * Un oraculo que mira cada 10 s dice cuando toca de verdad cada aviso: DESPUES no puede perder
 * ninguno ni darlo mas de {@link LimitWarnPlanner#MIN_WAIT_MILLIS} tarde con la pantalla encendida.
 */
public class LimitAlarmDayBenchmarkTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final String APP = "com.example.video";
    private static final String OTHER = "com.example.chat";
    private static final long DAY_START = at(0, 0);
    private static final long DAY_END = DAY_START + 24 * 3_600_000L;
    private static final long STEP = 10_000L;
    private static final int DAYS = 12;

    private static long at(int hour, int minute) {
        return LocalDateTime.of(2026, 12, 2, hour, minute).atZone(MADRID).toInstant().toEpochMilli();
    }

    /** Un dia de uso: sesiones de 1 a 40 min entre las 7:30 y las 23:30; dormido fuera de ellas. */
    private static final class Day implements UsageSource {
        final List<long[]> sessions = new ArrayList<>();
        final List<String> apps = new ArrayList<>();

        Day(long seed) {
            Random r = new Random(seed);
            long t = at(7, 30);
            while (true) {
                long start = t + (1 + r.nextInt(45)) * 60_000L + r.nextInt(60_000);
                long end = start + 60_000L + (long) (Math.pow(r.nextDouble(), 2) * 39 * 60_000L);
                if (end > at(23, 30)) break;
                // Dentro de una sesion se alternan las dos apps.
                while (start < end) {
                    long cut = Math.min(end, start + 20_000L + r.nextInt(15 * 60_000));
                    sessions.add(new long[]{start, cut});
                    apps.add(r.nextInt(3) < 2 ? APP : OTHER);
                    start = cut;
                }
                t = end;
            }
        }

        /** Primer instante >= t con la pantalla encendida, o -1 si ya no se enciende hoy. */
        long awakeFrom(long t) {
            for (long[] s : sessions) {
                if (t < s[1]) return Math.max(t, s[0]);
            }
            return -1L;
        }

        boolean awake(long t) {
            return awakeFrom(t) == t;
        }

        @Override
        public long foregroundMillis(String scope, long from, long to) {
            long sum = 0L;
            for (int i = 0; i < sessions.size(); i++) {
                if (!PHONE.equals(scope) && !apps.get(i).equals(scope)) continue;
                sum += Math.max(0L, Math.min(to, sessions.get(i)[1]) - Math.max(from, sessions.get(i)[0]));
            }
            return sum;
        }

        @Override
        public Map<String, Long> foregroundMillis(Collection<String> scopes, long from, long to) {
            Map<String, Long> out = new HashMap<>();
            for (String s : scopes) out.put(s, foregroundMillis(s, from, to));
            return out;
        }
    }

    private static final class Run implements LimitClock, LimitWarnPlanner.Marks {
        long now = DAY_START;
        int ticks;
        int ticksAsleep;
        /** aviso -> instante en que salio */
        final Map<String, Long> warnings = new HashMap<>();
        /** aviso -> fin de su tramo */
        final Map<String, Long> ends = new HashMap<>();

        @Override
        public long nowMillis() {
            return now;
        }

        @Override
        public ZoneId zone() {
            return MADRID;
        }

        private static String key(LimitWarnPlanner.Kind k, String target, int hours, long start) {
            return k + "|" + target + "|" + hours + "|" + start;
        }

        @Override
        public boolean has(LimitWarnPlanner.Kind k, String target, int hours, long start) {
            return warnings.containsKey(key(k, target, hours, start));
        }

        @Override
        public void mark(LimitWarnPlanner.Kind k, String target, int hours, long start) {
            warnings.put(key(k, target, hours, start), now);
        }

        long tick(Day day, List<RuleSpec> rules) {
            ticks++;
            if (!day.awake(now)) ticksAsleep++;
            LimitWarnPlanner.Plan plan = new LimitWarnPlanner(this).plan(rules, day, this);
            for (LimitWarnPlanner.Warning w : plan.warnings()) {
                mark(w.kind(), w.target(), w.limit().periodHours(), w.tramo().startMillis());
                ends.put(key(w.kind(), w.target(), w.limit().periodHours(), w.tramo().startMillis()),
                        w.tramo().endMillis());
            }
            return plan.nextAlarmMillis();
        }
    }

    private static Run before(Day day, List<RuleSpec> rules) {
        Run run = new Run();
        while (run.now < DAY_END) {
            run.tick(day, rules);
            run.now = new LimitWarnPlanner(run).nextAlarmMillis(rules);
        }
        return run;
    }

    private static Run after(Day day, List<RuleSpec> rules) {
        Run run = new Run();
        while (true) {
            run.now = day.awakeFrom(run.now);
            if (run.now < 0) return run;
            long next = run.tick(day, rules);
            assertTrue("la alarma siempre avanza", next >= run.now + LimitWarnPlanner.MIN_WAIT_MILLIS);
            run.now = next;
        }
    }

    private static Run oracle(Day day, List<RuleSpec> rules) {
        Run run = new Run();
        for (; run.now < DAY_END; run.now += STEP) {
            if (day.awake(run.now)) run.tick(day, rules);
        }
        return run;
    }

    private static void compare(String name, List<RuleSpec> rules) {
        int ticksBefore = 0, asleepBefore = 0, ticksAfter = 0, asleepAfter = 0;
        int due = 0, missedBefore = 0;
        long lateBefore = 0L, lateAfter = 0L;
        for (int seed = 1; seed <= DAYS; seed++) {
            Day day = new Day(seed);
            Run before = before(day, rules);
            Run after = after(day, rules);
            Run oracle = oracle(day, rules);
            ticksBefore += before.ticks;
            asleepBefore += before.ticksAsleep;
            ticksAfter += after.ticks;
            asleepAfter += after.ticksAsleep;
            for (Map.Entry<String, Long> e : oracle.warnings.entrySet()) {
                // Lo mas tarde que puede salir: el primer rato de pantalla tras la espera minima. Si para
                // entonces el tramo ya acabo, el aviso no tiene sentido y no cuenta.
                long latest = day.awakeFrom(e.getValue() + LimitWarnPlanner.MIN_WAIT_MILLIS);
                if (latest < 0 || latest >= oracle.ends.get(e.getKey())) continue;
                due++;
                Long old = before.warnings.get(e.getKey());
                if (old == null) missedBefore++; else lateBefore = Math.max(lateBefore, old - e.getValue());
                Long mine = after.warnings.get(e.getKey());
                assertTrue(name + " dia " + seed + ": se pierde " + e.getKey(), mine != null);
                assertTrue(name + " dia " + seed + ": tarde " + e.getKey(), mine <= latest);
                if (day.awakeFrom(e.getValue() + LimitWarnPlanner.MIN_WAIT_MILLIS)
                        == e.getValue() + LimitWarnPlanner.MIN_WAIT_MILLIS) {
                    lateAfter = Math.max(lateAfter, mine - e.getValue());
                }
            }
        }
        System.out.printf("BENCH alarma-limites [%s] por dia: comprobaciones %d -> %d | despertares %d -> %d | "
                        + "avisos debidos %d, perdidos %d -> 0 | retraso max. %d s -> %d s%n", name,
                ticksBefore / DAYS, ticksAfter / DAYS, asleepBefore / DAYS, asleepAfter / DAYS,
                due, missedBefore, lateBefore / 1000, lateAfter / 1000);
        assertTrue("nunca despierta el movil", asleepAfter == 0);
        assertTrue(name + ": " + ticksBefore + " -> " + ticksAfter, ticksAfter * 4 <= ticksBefore);
    }

    @Test
    public void unaAppConUnaHoraAlDia() {
        compare("app 60 min/dia", Arrays.asList(RuleSpec.of(APP, new LimitSpec(60, 24))));
    }

    @Test
    public void reglasCargadas() {
        compare("app 20 min/h y 90 min/dia, movil 30 min/h", Arrays.asList(
                RuleSpec.of(APP, new LimitSpec(20, 1), new LimitSpec(90, 24)),
                RuleSpec.of(UsageSource.PHONE, new LimitSpec(30, 1))));
    }
}
