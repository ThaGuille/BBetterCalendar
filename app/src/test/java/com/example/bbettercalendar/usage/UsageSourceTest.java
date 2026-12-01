package com.example.bbettercalendar.usage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertFalse;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.LimitEvaluator;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.RuleState;

import org.junit.After;
import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Fuente de uso: reconstruccion de intervalos con eventos falsos, app y movil sin exentos, una sola
// consulta por intervalo, horario y punto de sustitucion.
public class UsageSourceTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final long MIN = 60_000L;

    private static long at(int h, int m) {
        return LocalDateTime.of(2026, 12, 2, h, m).atZone(MADRID).toInstant().toEpochMilli();
    }

    private static ForegroundIntervals.Event fg(String pkg, long t) {
        return new ForegroundIntervals.Event(pkg, ForegroundIntervals.TYPE_FOREGROUND, t);
    }

    private static ForegroundIntervals.Event bg(String pkg, long t) {
        return new ForegroundIntervals.Event(pkg, ForegroundIntervals.TYPE_BACKGROUND, t);
    }

    /** Consulta falsa: reconstruye los eventos con el "ahora" dado y cuenta las llamadas. */
    private static final class FakeQuery implements RealUsageSource.Query {
        final List<ForegroundIntervals.Event> events;
        final long now;
        int calls;

        FakeQuery(long now, ForegroundIntervals.Event... events) {
            this.now = now;
            this.events = Arrays.asList(events);
        }

        @Override
        public Map<String, Long> foregroundMillis(long begin, long end) {
            calls++;
            return ForegroundIntervals.totals(events, begin, end, now);
        }
    }

    private static Set<String> set(String... s) {
        return new HashSet<>(Arrays.asList(s));
    }

    @After
    public void reset() {
        UsageSources.reset();
        LimitClocks.reset();
    }

    @Test
    public void usoAppEnTramo() {
        FakeQuery q = new FakeQuery(at(16, 50),
                fg("a", at(16, 5)), bg("a", at(16, 15)),
                fg("b", at(16, 20)), bg("b", at(16, 30)),
                fg("a", at(16, 40)), bg("a", at(16, 45)));
        RealUsageSource src = new RealUsageSource(q, Collections::emptySet);
        // tramo 16:00-17:00: a = 10 + 5 minutos, b = 10
        assertEquals(15 * MIN, src.foregroundMillis("a", at(16, 0), at(17, 0)));
        assertEquals(10 * MIN, src.foregroundMillis("b", at(16, 0), at(17, 0)));
        // el intervalo se recorta al rango consultado: 16:10-16:42 = 5 + 2 minutos de a
        assertEquals(7 * MIN, src.foregroundMillis("a", at(16, 10), at(16, 42)));
        // un paquete sin uso da 0
        assertEquals(0L, src.foregroundMillis("c", at(16, 0), at(17, 0)));
    }

    @Test
    public void usoMovilSinExentos() {
        FakeQuery q = new FakeQuery(at(16, 50),
                fg("juego", at(16, 0)), bg("juego", at(16, 10)),
                fg("launcher", at(16, 10)), bg("launcher", at(16, 20)),
                fg("teclado", at(16, 20)), bg("teclado", at(16, 25)),
                fg("chat", at(16, 25)), bg("chat", at(16, 30)));
        RealUsageSource src = new RealUsageSource(q, () -> set("launcher", "teclado"));
        assertEquals(15 * MIN, src.foregroundMillis(UsageSource.PHONE, at(16, 0), at(17, 0)));
        // una app exenta sigue teniendo su propio uso como app
        assertEquals(10 * MIN, src.foregroundMillis("launcher", at(16, 0), at(17, 0)));
    }

    @Test
    public void intervaloAbiertoHastaAhora() {
        long now = at(16, 42);
        FakeQuery q = new FakeQuery(now, fg("a", at(16, 30)));
        RealUsageSource src = new RealUsageSource(q, Collections::emptySet);
        // sigue abierto: se cierra en el "ahora" inyectado, no en el final del tramo
        assertEquals(12 * MIN, src.foregroundMillis("a", at(16, 0), at(17, 0)));
        // y si el rango termina antes que "ahora", gana el final del rango
        assertEquals(5 * MIN, src.foregroundMillis("a", at(16, 0), at(16, 35)));
        // la maquina pura con otro "ahora" da otro resultado: no usa el reloj del sistema
        Map<String, Long> later = ForegroundIntervals.totals(q.events, at(16, 0), at(17, 0), at(16, 55));
        assertEquals(25 * MIN, (long) later.get("a"));
    }

    @Test
    public void foregroundNuevoCierraElAnteriorSinBackground() {
        List<ForegroundIntervals.Event> ev = Arrays.asList(fg("a", at(16, 0)), fg("b", at(16, 10)),
                bg("b", at(16, 15)));
        Map<String, Long> t = ForegroundIntervals.totals(ev, at(16, 0), at(17, 0), at(16, 50));
        assertEquals(10 * MIN, (long) t.get("a"));
        assertEquals(5 * MIN, (long) t.get("b"));
    }

    @Test
    public void soloDentroDelHorario() {
        // Uso continuo de 16:00 a 16:42, regla 16:30-17:00 con limite de 1 h y 20 min: solo cuenta
        // lo de dentro del horario (12 min), asi que no esta agotada y le quedan 8.
        long now = at(16, 42);
        FakeQuery q = new FakeQuery(now, fg("a", at(16, 0)));
        RealUsageSource src = new RealUsageSource(q, Collections::emptySet);
        LimitSpec limit = new LimitSpec(20, 1);
        RuleSpec rule = RuleSpec.of("a", limit).withSchedule(RuleSpec.ALL_DAYS, 16 * 60 + 30, 17 * 60);
        LimitEvaluator evaluator = new LimitEvaluator(fixed(now));
        RuleState inside = evaluator.evaluate(rule, src.forScope("a"));
        assertFalse(inside.isPaused());
        assertEquals(12 * MIN, inside.limits().get(0).usedMillis());
        // el mismo uso con el horario ya terminado no cuenta nada
        RuleSpec outside = RuleSpec.of("a", limit).withSchedule(RuleSpec.ALL_DAYS, 8 * 60, 9 * 60);
        assertEquals(0L, evaluator.evaluate(outside, src.forScope("a")).limits().get(0).usedMillis());
    }

    /** Como el sistema: solo entrega los eventos desde el inicio del recorrido; recorta a [begin, end). */
    private static final class SystemLikeQuery implements RealUsageSource.Query {
        final List<ForegroundIntervals.Event> events;
        final long now;
        int calls;

        SystemLikeQuery(long now, ForegroundIntervals.Event... events) {
            this.now = now;
            this.events = Arrays.asList(events);
        }

        @Override
        public Map<String, Long> foregroundMillis(long begin, long end) {
            return foregroundMillis(begin, begin, end);
        }

        @Override
        public Map<String, Long> foregroundMillis(long walkFrom, long begin, long end) {
            calls++;
            List<ForegroundIntervals.Event> seen = new java.util.ArrayList<>();
            for (ForegroundIntervals.Event e : events) {
                if (e.time >= walkFrom && e.time < end) seen.add(e);
            }
            return ForegroundIntervals.totals(seen, begin, end, now);
        }
    }

    @Test
    public void sesionAbiertaAntesDelTramo() {
        LimitClocks.override(fixed(at(10, 30)));
        // abierta a las 09:50 y aun delante a las 10:30: en el tramo 10:00-11:00 lleva 30 min
        SystemLikeQuery q = new SystemLikeQuery(at(10, 30), fg("a", at(9, 50)));
        RealUsageSource src = new RealUsageSource(q, Collections::emptySet);
        assertEquals(30 * MIN, src.foregroundMillis("a", at(10, 0), at(11, 0)));
        assertEquals(1, q.calls);
    }

    @Test
    public void sesionAbiertaAntesDelTramoMovil() {
        LimitClocks.override(fixed(at(10, 30)));
        SystemLikeQuery q = new SystemLikeQuery(at(10, 30),
                fg("a", at(9, 50)), bg("a", at(10, 10)),
                fg("launcher", at(10, 10)), bg("launcher", at(10, 15)),
                fg("b", at(10, 15)));
        RealUsageSource src = new RealUsageSource(q, () -> set("launcher"));
        Map<String, Long> m = src.foregroundMillis(Arrays.asList("a", UsageSource.PHONE),
                at(10, 0), at(11, 0));
        assertEquals(10 * MIN, (long) m.get("a"));
        // movil: a 10 min + b 15 min, sin el launcher
        assertEquals(25 * MIN, (long) m.get(UsageSource.PHONE));
        assertEquals(1, q.calls);
    }

    @Test
    public void unaSolaConsulta() {
        FakeQuery q = new FakeQuery(at(16, 50), fg("a", at(16, 0)), bg("a", at(16, 10)),
                fg("b", at(16, 10)), bg("b", at(16, 20)));
        RealUsageSource src = new RealUsageSource(q, Collections::emptySet);
        Map<String, Long> both = src.foregroundMillis(Arrays.asList("a", UsageSource.PHONE),
                at(16, 0), at(17, 0));
        assertEquals(1, q.calls);
        assertEquals(10 * MIN, (long) both.get("a"));
        assertEquals(20 * MIN, (long) both.get(UsageSource.PHONE));
        src.foregroundMillis("a", at(16, 0), at(17, 0));
        assertEquals(2, q.calls);
    }

    @Test
    public void sustitucionPublicadaDevuelveLaRealAlQuitarla() {
        UsageSource real = (scope, from, to) -> 1L;
        UsageSource fake = (scope, from, to) -> 2L;
        assertSame(real, UsageSources.current(real));
        UsageSources.override(fake);
        assertSame(fake, UsageSources.current(real));
        UsageSources.reset();
        assertSame(real, UsageSources.current(real));
        LimitClock c = LimitClocks.system();
        LimitClocks.override(fixed(5L));
        assertEquals(5L, LimitClocks.current().nowMillis());
        LimitClocks.reset();
        assertSame(c, LimitClocks.current());
    }

    private static LimitClock fixed(final long now) {
        return new LimitClock() {
            @Override
            public long nowMillis() {
                return now;
            }

            @Override
            public ZoneId zone() {
                return MADRID;
            }
        };
    }
}
