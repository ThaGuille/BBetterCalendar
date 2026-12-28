package com.example.bbettercalendar.usage.limits;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Avisos por limite y tramo con reloj falso (2 dic 2026, Europe/Madrid). */
public class LimitWarnPlannerTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final String APP = "com.example.app";

    private static long at(int hour, int minute) {
        return LocalDateTime.of(2026, 12, 2, hour, minute).atZone(MADRID).toInstant().toEpochMilli();
    }

    private static long min(long m) {
        return m * 60_000L;
    }

    private static final class FakeClock implements LimitClock {
        long now;

        FakeClock(long now) {
            this.now = now;
        }

        @Override
        public long nowMillis() {
            return now;
        }

        @Override
        public ZoneId zone() {
            return MADRID;
        }
    }

    /** Uso falso por ambito: intervalos en primer plano; cuenta las consultas. */
    private static final class FakeSource implements UsageSource {
        final Map<String, List<long[]>> intervals = new HashMap<>();
        int windowQueries;

        FakeSource add(String scope, long from, long to) {
            List<long[]> l = intervals.get(scope);
            if (l == null) {
                l = new ArrayList<>();
                intervals.put(scope, l);
            }
            l.add(new long[]{from, to});
            return this;
        }

        @Override
        public long foregroundMillis(String scope, long fromMillis, long toMillis) {
            long sum = 0L;
            List<long[]> l = intervals.get(scope);
            if (l == null) return 0L;
            for (long[] i : l) {
                long a = Math.max(i[0], fromMillis);
                long b = Math.min(i[1], toMillis);
                if (b > a) sum += b - a;
            }
            return sum;
        }

        @Override
        public Map<String, Long> foregroundMillis(Collection<String> scopes, long fromMillis,
                                                  long toMillis) {
            windowQueries++;
            Map<String, Long> out = new HashMap<>();
            for (String s : scopes) out.put(s, foregroundMillis(s, fromMillis, toMillis));
            return out;
        }
    }

    private static final class MemoryMarks implements LimitWarnPlanner.Marks {
        final Set<String> keys = new HashSet<>();

        private static String key(LimitWarnPlanner.Kind k, String t, int p, long s) {
            return k + "|" + t + "|" + p + "|" + s;
        }

        @Override
        public boolean has(LimitWarnPlanner.Kind kind, String target, int periodHours, long start) {
            return keys.contains(key(kind, target, periodHours, start));
        }

        @Override
        public void mark(LimitWarnPlanner.Kind kind, String target, int periodHours, long start) {
            keys.add(key(kind, target, periodHours, start));
        }
    }

    /** Un tick como el del comprobador: planifica y marca lo que avisa. */
    private static LimitWarnPlanner.Plan tick(FakeClock clock, List<RuleSpec> rules,
                                              FakeSource usage, MemoryMarks marks) {
        LimitWarnPlanner.Plan plan = new LimitWarnPlanner(clock).plan(rules, usage, marks);
        for (LimitWarnPlanner.Warning w : plan.warnings()) {
            marks.mark(w.kind(), w.target(), w.limit().periodHours(), w.tramo().startMillis());
        }
        return plan;
    }

    private static List<RuleSpec> rules(RuleSpec... r) {
        return Arrays.asList(r);
    }

    private static int count(LimitWarnPlanner.Plan plan, LimitWarnPlanner.Kind kind) {
        int n = 0;
        for (LimitWarnPlanner.Warning w : plan.warnings()) {
            if (w.kind() == kind) n++;
        }
        return n;
    }

    @Test
    public void avisoAntesUnaVezPorTramo() {
        List<RuleSpec> rules = rules(RuleSpec.of(APP, new LimitSpec(20, 1)));
        FakeClock clock = new FakeClock(at(16, 10));
        FakeSource usage = new FakeSource().add(APP, at(16, 0), at(16, 14));
        MemoryMarks marks = new MemoryMarks();

        // 14 min usados de 20: faltan 6, todavia no.
        assertTrue(tick(clock, rules, usage, marks).warnings().isEmpty());

        // 16 min usados: faltan 4 -> aviso "antes" con los minutos que quedan.
        clock.now = at(16, 16);
        usage.add(APP, at(16, 14), at(16, 16));
        LimitWarnPlanner.Plan plan = tick(clock, rules, usage, marks);
        assertEquals(1, plan.warnings().size());
        LimitWarnPlanner.Warning w = plan.warnings().get(0);
        assertEquals(LimitWarnPlanner.Kind.BEFORE, w.kind());
        assertEquals(APP, w.target());
        assertEquals(4, w.minutesLeft());

        // En el mismo tramo no se repite aunque siga el uso.
        clock.now = at(16, 19);
        usage.add(APP, at(16, 16), at(16, 19));
        assertEquals(0, count(tick(clock, rules, usage, marks), LimitWarnPlanner.Kind.BEFORE));
    }

    @Test
    public void avisoAgotadoUnaVezPorTramo() {
        List<RuleSpec> rules = rules(RuleSpec.of(APP, new LimitSpec(20, 1)));
        FakeClock clock = new FakeClock(at(16, 21));
        FakeSource usage = new FakeSource().add(APP, at(16, 0), at(16, 21));
        MemoryMarks marks = new MemoryMarks();

        // Agotado de golpe: sale solo "agotado" (el "antes" ya no tiene sentido), con la vuelta.
        LimitWarnPlanner.Plan plan = tick(clock, rules, usage, marks);
        assertEquals(1, plan.warnings().size());
        LimitWarnPlanner.Warning w = plan.warnings().get(0);
        assertEquals(LimitWarnPlanner.Kind.REACHED, w.kind());
        assertEquals(at(17, 0), w.releaseAtMillis());
        assertFalse(w.returnsTomorrow());

        clock.now = at(16, 26);
        assertTrue(tick(clock, rules, usage, marks).warnings().isEmpty());
        clock.now = at(16, 59);
        assertTrue(tick(clock, rules, usage, marks).warnings().isEmpty());
    }

    @Test
    public void avisoAgotadoDelDiaVuelveManana() {
        List<RuleSpec> rules = rules(RuleSpec.of(APP, new LimitSpec(60, 24)));
        FakeClock clock = new FakeClock(at(18, 0));
        FakeSource usage = new FakeSource().add(APP, at(10, 0), at(11, 0));
        LimitWarnPlanner.Plan plan = tick(clock, rules, usage, new MemoryMarks());
        assertEquals(1, plan.warnings().size());
        assertTrue(plan.warnings().get(0).returnsTomorrow());
    }

    // ---- F1 de la revision: "agotado" dice la misma vuelta que la portada (recortada al horario)

    @Test
    public void avisoAgotadoVuelveAlFinalDelHorarioSiEsAnteriorAlFinalDelTramo() {
        // Horario 08:00-17:30; limite de 20 min por hora agotado a las 17:21: vuelve a las 17:30.
        List<RuleSpec> rules = rules(RuleSpec.of(APP, new LimitSpec(20, 1))
                .withSchedule(RuleSpec.ALL_DAYS, 8 * 60, 17 * 60 + 30));
        FakeClock clock = new FakeClock(at(17, 21));
        FakeSource usage = new FakeSource().add(APP, at(17, 0), at(17, 21));

        LimitWarnPlanner.Plan plan = tick(clock, rules, usage, new MemoryMarks());

        assertEquals(1, plan.warnings().size());
        assertEquals(at(17, 30), plan.warnings().get(0).releaseAtMillis());
        assertFalse(plan.warnings().get(0).returnsTomorrow());
    }

    @Test
    public void avisoAgotadoDeLimiteDe24hConHorarioVuelveAlFinalDelHorarioNoManana() {
        List<RuleSpec> rules = rules(RuleSpec.of(APP, new LimitSpec(60, 24))
                .withSchedule(RuleSpec.ALL_DAYS, 8 * 60, 17 * 60 + 30));
        FakeClock clock = new FakeClock(at(12, 0));
        FakeSource usage = new FakeSource().add(APP, at(10, 0), at(11, 0));

        LimitWarnPlanner.Plan plan = tick(clock, rules, usage, new MemoryMarks());

        assertEquals(1, plan.warnings().size());
        assertEquals(at(17, 30), plan.warnings().get(0).releaseAtMillis());
        assertFalse(plan.warnings().get(0).returnsTomorrow());
    }

    @Test
    public void seRepitenEnElTramoSiguiente() {
        List<RuleSpec> rules = rules(RuleSpec.of(APP, new LimitSpec(20, 1)));
        FakeClock clock = new FakeClock(at(16, 16));
        FakeSource usage = new FakeSource().add(APP, at(16, 0), at(16, 16));
        MemoryMarks marks = new MemoryMarks();

        assertEquals(1, count(tick(clock, rules, usage, marks), LimitWarnPlanner.Kind.BEFORE));
        clock.now = at(16, 21);
        usage.add(APP, at(16, 16), at(16, 21));
        assertEquals(1, count(tick(clock, rules, usage, marks), LimitWarnPlanner.Kind.REACHED));

        // 17:00-17:21: el tramo nuevo empieza de cero y los dos avisos vuelven a tocar.
        clock.now = at(17, 16);
        usage.add(APP, at(17, 0), at(17, 16));
        LimitWarnPlanner.Plan before = tick(clock, rules, usage, marks);
        assertEquals(1, count(before, LimitWarnPlanner.Kind.BEFORE));
        assertEquals(at(17, 0), before.warnings().get(0).tramo().startMillis());

        clock.now = at(17, 21);
        usage.add(APP, at(17, 16), at(17, 21));
        LimitWarnPlanner.Plan reached = tick(clock, rules, usage, marks);
        assertEquals(1, count(reached, LimitWarnPlanner.Kind.REACHED));
        assertEquals(at(18, 0), reached.warnings().get(0).releaseAtMillis());
    }

    @Test
    public void cadaLimiteDeLaReglaAvisaPorSuCuenta() {
        // 30 min cada hora y 60 min cada 3 h: el de 3 h se agota a las 17:40 con 60 min acumulados.
        List<RuleSpec> rules = rules(RuleSpec.of(APP, new LimitSpec(30, 1), new LimitSpec(60, 3)));
        FakeClock clock = new FakeClock(at(17, 40));
        FakeSource usage = new FakeSource()
                .add(APP, at(15, 0), at(15, 30))
                .add(APP, at(17, 0), at(17, 30));
        MemoryMarks marks = new MemoryMarks();
        LimitWarnPlanner.Plan plan = tick(clock, rules, usage, marks);
        // 1 h: 30 de 30 (agotado). 3 h (15:00-18:00): 60 de 60 (agotado).
        assertEquals(2, count(plan, LimitWarnPlanner.Kind.REACHED));
        assertTrue(tick(clock, rules, usage, marks).warnings().isEmpty());
    }

    @Test
    public void reglaDelMovilAvisaConSuPropioUso() {
        RuleSpec phone = RuleSpec.of(UsageSource.PHONE, new LimitSpec(30, 1));
        FakeClock clock = new FakeClock(at(9, 27));
        FakeSource usage = new FakeSource().add(UsageSource.PHONE, at(9, 0), at(9, 27));
        LimitWarnPlanner.Plan plan = tick(clock, rules(phone), usage, new MemoryMarks());
        assertEquals(1, plan.warnings().size());
        assertEquals(UsageSource.PHONE, plan.warnings().get(0).target());
        assertEquals(3, plan.warnings().get(0).minutesLeft());
    }

    @Test
    public void reglaApagadaOSinAvisoPrevioUtilNoAvisaAntes() {
        FakeClock clock = new FakeClock(at(16, 16));
        FakeSource usage = new FakeSource().add(APP, at(16, 0), at(16, 16));
        // Apagada: nada.
        assertTrue(tick(clock, rules(RuleSpec.of(APP, new LimitSpec(20, 1)).withEnabled(false)),
                usage, new MemoryMarks()).warnings().isEmpty());
        // Limite de 5 min con aviso de 5: no hay ventana de aviso (saldria con 0 min de uso).
        FakeSource fresh = new FakeSource();
        clock.now = at(16, 1);
        assertTrue(tick(clock, rules(RuleSpec.of(APP, new LimitSpec(5, 1))), fresh,
                new MemoryMarks()).warnings().isEmpty());
    }

    @Test
    public void unaConsultaDeUsoPorIntervaloYTick() {
        // App y movil con el mismo periodo comparten intervalo: una sola consulta por tick.
        List<RuleSpec> rules = rules(
                RuleSpec.of(APP, new LimitSpec(20, 1)),
                RuleSpec.of("com.example.other", new LimitSpec(20, 1)),
                RuleSpec.of(UsageSource.PHONE, new LimitSpec(30, 1)));
        FakeClock clock = new FakeClock(at(16, 16));
        FakeSource usage = new FakeSource();
        tick(clock, rules, usage, new MemoryMarks());
        assertEquals(1, usage.windowQueries);

        // Un limite de 24 h anade solo su propio intervalo.
        usage.windowQueries = 0;
        List<RuleSpec> two = rules(RuleSpec.of(APP, new LimitSpec(20, 1), new LimitSpec(90, 24)));
        tick(clock, two, usage, new MemoryMarks());
        assertEquals(2, usage.windowQueries);
    }

    @Test
    public void siguienteAlarmaEsLoQueLleguePrimeroEntreCincoMinutosYElFinDelTramo() {
        FakeClock clock = new FakeClock(at(16, 42));
        List<RuleSpec> hourly = rules(RuleSpec.of(APP, new LimitSpec(20, 1)));
        // 16:42 + 5 = 16:47 llega antes que las 17:00.
        assertEquals(at(16, 47), new LimitWarnPlanner(clock).nextAlarmMillis(hourly));

        // 16:57: el fin del tramo (17:00) llega antes que 17:02.
        clock.now = at(16, 57);
        assertEquals(at(17, 0), new LimitWarnPlanner(clock).nextAlarmMillis(hourly));

        // Con un limite de 24 h el tramo acaba a medianoche: manda el sondeo de 5 min.
        clock.now = at(16, 42);
        List<RuleSpec> daily = rules(RuleSpec.of(APP, new LimitSpec(20, 24)));
        assertEquals(at(16, 47), new LimitWarnPlanner(clock).nextAlarmMillis(daily));

        // Con varios limites cuenta el final de tramo mas cercano.
        clock.now = at(16, 58);
        List<RuleSpec> mixed = rules(RuleSpec.of(APP, new LimitSpec(90, 24)),
                RuleSpec.of(UsageSource.PHONE, new LimitSpec(30, 2)));
        assertEquals(at(17, 3), new LimitWarnPlanner(clock).nextAlarmMillis(mixed));
        clock.now = at(17, 58);
        assertEquals(at(18, 0), new LimitWarnPlanner(clock).nextAlarmMillis(mixed));
    }

    @Test
    public void siguienteAlarmaIgnoraReglasApagadasYNoHayNadaQueVigilar() {
        FakeClock clock = new FakeClock(at(16, 42));
        LimitWarnPlanner planner = new LimitWarnPlanner(clock);
        assertEquals(0L, planner.nextAlarmMillis(Collections.<RuleSpec>emptyList()));
        assertEquals(0L, planner.nextAlarmMillis(
                rules(RuleSpec.of(APP, new LimitSpec(20, 1)).withEnabled(false))));
    }

    @Test
    public void elPlanNoMiraAntesDeQuePuedaHaberUnAviso() {
        FakeClock clock = new FakeClock(at(16, 42));
        LimitWarnPlanner planner = new LimitWarnPlanner(clock);
        MemoryMarks marks = new MemoryMarks();
        // Sin uso, faltan 15 min para el aviso de "quedan 5" de 20: 16:57.
        List<RuleSpec> hourly = rules(RuleSpec.of(APP, new LimitSpec(20, 1)));
        assertEquals(at(16, 57), planner.plan(hourly, new FakeSource(), marks).nextAlarmMillis());

        // A las 16:50 ya no cabe en el tramo: 15 min dentro del siguiente (17:15).
        clock.now = at(16, 50);
        assertEquals(at(17, 15), planner.plan(hourly, new FakeSource(), marks).nextAlarmMillis());

        // Pasado el aviso previo (17 min usados), el siguiente umbral es el limite.
        FakeSource used = new FakeSource().add(APP, at(16, 20), at(16, 37));
        assertEquals(at(16, 53), planner.plan(hourly, used, marks).nextAlarmMillis());

        // Con mucho margen manda el tope de 30 min; a segundos del umbral, el minimo de 1 min.
        List<RuleSpec> daily = rules(RuleSpec.of(APP, new LimitSpec(120, 24)));
        assertEquals(at(17, 20), planner.plan(daily, new FakeSource(), marks).nextAlarmMillis());
        FakeSource almost = new FakeSource().add(APP, at(16, 20), at(16, 35) - 5_000L);
        assertEquals(at(16, 51), planner.plan(hourly, almost, marks).nextAlarmMillis());

        // Nada que vigilar.
        assertEquals(0L, planner.plan(rules(), new FakeSource(), marks).nextAlarmMillis());
    }

    @Test
    public void quinceMinutosEnDosHorasNoUsaLaAlarmaDeCincoSiElTramoAcabaAntes() {
        FakeClock clock = new FakeClock(at(17, 59) + min(0));
        assertEquals(at(18, 0), new LimitWarnPlanner(clock).nextAlarmMillis(
                rules(RuleSpec.of(APP, new LimitSpec(30, 2)))));
    }

    @Test
    public void movilSiempreVigilado() {
        RuleSpec phone = RuleSpec.of(UsageSource.PHONE, new LimitSpec(30, 1));
        assertEquals(1, LimitWarnPlanner.watched(rules(phone)).size());
        assertTrue(LimitWarnPlanner.watched(rules(phone.withEnabled(false))).isEmpty());
    }

    // ---- Ajustes no se tapa nunca: una regla antigua sobre el ya no avisa

    @Test
    public void unaReglaSobreUnaAppQueNuncaSeTapaNoSeVigila() {
        Set<String> never = new HashSet<>(Arrays.asList("com.android.settings", UsageSource.PHONE));
        RuleSpec settings = RuleSpec.of("com.android.settings", new LimitSpec(1, 1));
        RuleSpec app = RuleSpec.of(APP, new LimitSpec(20, 1));
        RuleSpec phone = RuleSpec.of(UsageSource.PHONE, new LimitSpec(30, 1));

        assertEquals(Arrays.asList(app, phone),
                LimitWarnPlanner.watched(rules(settings, app, phone), never));
        assertTrue(LimitWarnPlanner.watched(rules(settings), never).isEmpty());
    }

    // ---- F2 de la revision: fuera del horario el uso no cuenta, no hay nada que mirar cada minuto

    @Test
    public void pasadoElHorarioNoSeMiraCadaMinuto() {
        // 24 min de 30 dentro del horario 09-17: a las 17:30 ya no puede crecer hasta manana.
        List<RuleSpec> rules = rules(RuleSpec.of(APP, new LimitSpec(30, 24))
                .withSchedule(RuleSpec.ALL_DAYS, 9 * 60, 17 * 60));
        FakeClock clock = new FakeClock(at(17, 30));
        FakeSource usage = new FakeSource().add(APP, at(10, 0), at(10, 24));

        assertEquals(at(18, 0), tick(clock, rules, usage, new MemoryMarks()).nextAlarmMillis());
    }

    @Test
    public void antesDelHorarioYEnDiaExcluidoSeMiraAlAbrirseOAlAcabarElTramo() {
        RuleSpec hourly = RuleSpec.of(APP, new LimitSpec(20, 1))
                .withSchedule(RuleSpec.ALL_DAYS, 9 * 60 + 30, 17 * 60);
        FakeClock clock = new FakeClock(at(9, 10));
        assertEquals(at(9, 30),
                tick(clock, rules(hourly), new FakeSource(), new MemoryMarks()).nextAlarmMillis());

        // 2 dic 2026 es miercoles (bit 2): fuera de dias, el final del tramo.
        clock.now = at(9, 45);
        RuleSpec notToday = hourly.withSchedule(RuleSpec.ALL_DAYS & ~(1 << 2), 9 * 60, 17 * 60);
        assertEquals(at(10, 0),
                tick(clock, rules(notToday), new FakeSource(), new MemoryMarks()).nextAlarmMillis());
    }

    @Test
    public void subirElLimite_retiraElAgotadoYVuelveAAvisarConElNuevo() {
        long start = java.time.LocalDate.of(2026, 12, 2).atTime(16, 0).atZone(MADRID).toInstant().toEpochMilli();
        long min = 60_000L;
        FakeClock clock = new FakeClock(start + 20 * min);
        FakeSource usage = new FakeSource().add("com.a", start, start + 20 * min);
        MemoryMarks marks = new MemoryMarks();
        List<RuleSpec> before = rules(RuleSpec.of("com.a", new LimitSpec(20, 1)));
        assertEquals(LimitWarnPlanner.Kind.REACHED, tick(clock, before, usage, marks).warnings().get(0).kind());
        assertTrue(tick(clock, before, usage, marks).outdated().isEmpty());

        List<RuleSpec> after = rules(RuleSpec.of("com.a", new LimitSpec(40, 1)));
        LimitWarnPlanner.Plan plan = tick(clock, after, usage, marks);
        assertTrue(plan.warnings().isEmpty());
        assertEquals(1, plan.outdated().size());
        assertEquals(LimitWarnPlanner.Kind.REACHED, plan.outdated().get(0).kind);
        assertTrue(plan.outdated().get(0).isWatched(after));
        assertFalse(plan.outdated().get(0).isWatched(rules()));

        marks.keys.clear(); // lo que hace el comprobador al retirarlo
        usage.add("com.a", start + 20 * min, start + 40 * min);
        clock.now = start + 40 * min;
        assertEquals(LimitWarnPlanner.Kind.REACHED, tick(clock, after, usage, marks).warnings().get(0).kind());
    }
}
