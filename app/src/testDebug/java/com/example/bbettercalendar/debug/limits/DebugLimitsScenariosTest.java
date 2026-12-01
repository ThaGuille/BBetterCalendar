package com.example.bbettercalendar.debug.limits;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.LimitEvaluator;
import com.example.bbettercalendar.limits.LimitState;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.RuleState;
import com.example.bbettercalendar.limits.Tramo;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.usage.UsageSource;
import com.example.bbettercalendar.usage.UsageSources;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Escenarios fijos de depuracion (§6): reloj, reglas, uso y pausas cargados por el gancho. */
public class DebugLimitsScenariosTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final String A = LimitScenarios.A;
    private static final String B = LimitScenarios.B;
    private static final String C = LimitScenarios.C;
    private static final String PHONE = RuleSpec.PHONE;

    private InMemoryLimitDao dao;
    private LimitRulesRepository repo;
    private final List<String> enforced = new ArrayList<>();
    private final UsageSource real = new UsageSource() {
        @Override
        public long foregroundMillis(String scope, long fromMillis, long toMillis) {
            return 0L;
        }
    };

    @Before
    public void setUp() {
        dao = new InMemoryLimitDao();
        repo = new LimitRulesRepository(dao, Runnable::run);
        LimitClocks.reset();
        UsageSources.reset();
    }

    @After
    public void tearDown() {
        LimitClocks.reset();
        UsageSources.reset();
    }

    private String load(String name) {
        return DebugLimits.loadScenario(name, repo, enforced::add, MADRID);
    }

    private static long at(int day, int hour, int minute) {
        return LocalDate.of(2026, 12, day).atTime(hour, minute).atZone(MADRID).toInstant().toEpochMilli();
    }

    private int tramoMinutes(String scope) {
        LimitClock c = LimitClocks.current();
        long from = Tramo.containing(c, 1).startMillis();
        return (int) (UsageSources.current(real).foregroundMillis(scope, from, c.nowMillis()) / 60_000L);
    }

    private int todayMinutes(String scope) {
        LimitClock c = LimitClocks.current();
        long from = Tramo.containing(c, 24).startMillis();
        return (int) (UsageSources.current(real).foregroundMillis(scope, from, c.nowMillis()) / 60_000L);
    }

    private RuleState state(String target) {
        return new LimitEvaluator(LimitClocks.current()).evaluate(repo.get(target),
                UsageSources.current(real).forScope(target));
    }

    @Test
    public void escenarioReglas() {
        assertEquals("scenario loaded: reglas", load("reglas"));
        assertEquals(at(2, 16, 42), LimitClocks.current().nowMillis());
        assertEquals(4, repo.getAll().size());
        assertEquals(30, repo.get(PHONE).limits().get(0).minutes());
        assertEquals(180, repo.get(PHONE).limits().get(1).minutes());
        assertTrue(repo.get(PHONE).enabled());
        assertEquals(2, repo.get(A).limits().size());
        assertEquals(1, repo.get(B).limits().size());
        assertEquals(1, repo.get(C).limits().size());

        assertEquals(18, tramoMinutes(PHONE));
        assertEquals(134, todayMinutes(PHONE));
        assertEquals(12, tramoMinutes(A));
        assertEquals(41, todayMinutes(A));
        assertEquals(20, tramoMinutes(B));
        assertEquals(52, todayMinutes(B));
        assertEquals(6, tramoMinutes(C));
        assertEquals(21, todayMinutes(C));

        // B esta agotada y en pausa hasta las 17:00; las demas siguen con margen.
        assertTrue(state(B).isPaused());
        assertEquals(at(2, 17, 0), state(B).releaseAtMillis());
        assertFalse(state(A).isPaused());
        assertFalse(state(C).isPaused());
        assertFalse(state(PHONE).isPaused());
        assertEquals(at(2, 17, 0), repo.currentPause(B, LimitClocks.current().nowMillis()).releaseAtMillis);
        // las apps con regla quedan seguidas y con el puente instantBlock
        assertTrue(enforced.containsAll(java.util.Arrays.asList(A, B, C)));
        assertFalse(enforced.contains(PHONE));
    }

    @Test
    public void escenarioPrimerDia() {
        assertEquals("scenario loaded: primer-dia", load("primer-dia"));
        assertEquals(at(2, 16, 42), LimitClocks.current().nowMillis());
        assertEquals(1, repo.getAll().size());
        RuleSpec phone = repo.get(PHONE);
        assertFalse(phone.enabled());
        assertEquals(30, phone.limits().get(0).minutes());
        assertEquals(1, phone.limits().get(0).periodHours());
        assertEquals(18, tramoMinutes(PHONE));
        assertEquals(134, todayMinutes(PHONE));
        assertEquals(72, todayMinutes(A));
        assertEquals(52, todayMinutes(B));
        assertEquals(21, todayMinutes(C));
        assertTrue(enforced.isEmpty());
        assertNull(repo.currentPause(PHONE, at(2, 16, 42)));
    }

    @Test
    public void escenarioUltimos5() {
        assertEquals("scenario loaded: ultimos-5", load("ultimos-5"));
        assertEquals(at(2, 16, 42), LimitClocks.current().nowMillis());
        assertEquals(1, repo.getAll().size());
        assertEquals(16, tramoMinutes(A));
        assertEquals(45, todayMinutes(A));
        RuleState a = state(A);
        assertFalse(a.isPaused());
        assertEquals(LimitState.Status.ULTIMOS, a.limits().get(0).status());
    }

    @Test
    public void escenarioPausaDia() {
        assertEquals("scenario loaded: pausa-dia", load("pausa-dia"));
        assertEquals(at(2, 16, 42), LimitClocks.current().nowMillis());
        assertEquals(4, tramoMinutes(A));
        assertEquals(60, todayMinutes(A));
        RuleState a = state(A);
        assertTrue(a.isPaused());
        long tomorrow = at(3, 0, 0);
        assertEquals(tomorrow, a.releaseAtMillis());
        assertNotNull(repo.currentPause(A, LimitClocks.current().nowMillis()));
        assertEquals(tomorrow, repo.currentPause(A, LimitClocks.current().nowMillis()).releaseAtMillis);
    }

    @Test
    public void escenarioPausaMovil() {
        assertEquals("scenario loaded: pausa-movil", load("pausa-movil"));
        assertEquals(at(2, 16, 53), LimitClocks.current().nowMillis());
        assertEquals(30, tramoMinutes(PHONE));
        assertEquals(146, todayMinutes(PHONE));
        RuleState phone = state(PHONE);
        assertTrue(phone.isPaused());
        assertEquals(at(2, 17, 0), phone.releaseAtMillis());
        assertEquals(at(2, 17, 0),
                repo.currentPause(PHONE, LimitClocks.current().nowMillis()).releaseAtMillis);
    }

    @Test
    public void cargarOtroEscenarioReemplazaReglasYPausasYRealLosVuelveALosReales() {
        load("reglas");
        load("ultimos-5");
        assertEquals(1, repo.getAll().size());
        assertNull(repo.currentPause(B, at(2, 16, 42)));

        assertEquals("scenario loaded: real", load("real"));
        assertFalse(LimitClocks.isOverridden());
        assertFalse(UsageSources.isOverridden());
        assertSame(real, UsageSources.current(real));
        assertEquals("scenario unknown: nada", load("nada"));
    }

    @Test
    public void ruleCommandCreaYQuitaUnaReglaReal() {
        String saved = DebugLimits.ruleCommand(A, 5, 1, false, repo, enforced::add);
        assertEquals("rule saved: target=" + A + " minutes=5 period=1", saved);
        assertEquals(5, repo.get(A).limits().get(0).minutes());
        assertEquals(1, repo.get(A).limits().get(0).periodHours());
        assertEquals(java.util.Collections.singletonList(A), enforced);

        String phone = DebugLimits.ruleCommand("phone", 30, 1, false, repo, enforced::add);
        assertEquals("rule saved: target=@phone minutes=30 period=1", phone);
        assertEquals(1, enforced.size());

        assertEquals("rule removed: target=" + A, DebugLimits.ruleCommand(A, 0, 0, true, repo, enforced::add));
        assertNull(repo.get(A));
        // Para probar el cierre se admite una regla de 1 minuto; el resto de la validacion se mantiene.
        assertEquals("rule saved: target=" + A + " minutes=1 period=1", DebugLimits.ruleCommand(A, 1, 1, false, repo, enforced::add));
        assertTrue(DebugLimits.ruleCommand(A, 90, 1, false, repo, enforced::add).startsWith("rule rejected"));
        assertTrue(DebugLimits.ruleCommand(A, 5, 5, false, repo, enforced::add).startsWith("rule rejected"));
    }
}
