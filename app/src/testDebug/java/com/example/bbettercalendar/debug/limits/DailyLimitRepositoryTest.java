package com.example.bbettercalendar.debug.limits;

import com.example.bbettercalendar.limits.LimitClocks;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.limits.DailyLimit;
import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;

import org.junit.Before;
import org.junit.Test;

import java.time.ZoneId;
import java.util.List;

/**
 * El limite diario de las pantallas actuales (detalle de app, Tiempo de pantalla, Progreso) contra el
 * repositorio de reglas: se guarda como limite de 24 horas y se lee de ahi.
 */
public class DailyLimitRepositoryTest {

    private static final long NOW = 1_800_000_000_000L;

    private static LimitClock clock(final long now) {
        return new LimitClock() {
            @Override public long nowMillis() { return now; }
            @Override public ZoneId zone() { return ZoneId.of("Europe/Madrid"); }
        };
    }

    private InMemoryLimitDao dao;
    private LimitRulesRepository repo;

    @Before
    public void setUp() {
        dao = new InMemoryLimitDao();
        repo = new LimitRulesRepository(dao, Runnable::run);
        LimitClocks.override(clock(NOW));
    }

    @After
    public void tearDown() {
        LimitClocks.reset();
    }

    @Test
    public void limiteDiarioSeGuardaComo24h() {
        assertTrue(repo.saveDailyLimit("com.a", 60, clock(NOW)).isValid());
        RuleSpec rule = repo.get("com.a");
        assertNotNull(rule);
        assertTrue(rule.enabled());
        assertEquals(1, rule.limits().size());
        assertEquals(new LimitSpec(60, 24), rule.limits().get(0));
        assertEquals(RuleSpec.DEFAULT_WARN_MINUTES, rule.warnBeforeMinutes());
        assertEquals(NOW, dao.getRule("com.a").createdAtMillis);

        // cambiar el valor reemplaza el de 24 h y conserva la fecha de inicio
        repo.saveDailyLimit("com.a", 90, clock(NOW + 1000));
        assertEquals(1, repo.get("com.a").limits().size());
        assertEquals(new LimitSpec(90, 24), repo.get("com.a").limits().get(0));
        assertEquals(NOW, dao.getRule("com.a").createdAtMillis);

        // el aviso previo se guarda en la regla
        repo.setWarnBefore("com.a", 10);
        assertEquals(10, repo.get("com.a").warnBeforeMinutes());
        assertEquals(10, repo.warnBeforeMinutes("com.a"));
        assertEquals(new LimitSpec(90, 24), repo.get("com.a").limits().get(0));
    }

    @Test
    public void limiteDiarioSeGuardaComo24hSumandoseAUnLimiteDeTramo() {
        repo.save(RuleSpec.of("com.a", new LimitSpec(20, 1)), clock(NOW));
        repo.saveDailyLimit("com.a", 60, clock(NOW));
        RuleSpec rule = repo.get("com.a");
        assertEquals(2, rule.limits().size());
        assertEquals(new LimitSpec(20, 1), rule.limits().get(0));
        assertEquals(new LimitSpec(60, 24), rule.limits().get(1));
    }

    @Test
    public void limiteDiarioSeGuardaComo24hSustituyendoElTramoMasLargoConDosNoDiarios() {
        repo.save(RuleSpec.of("com.a", new LimitSpec(20, 1), new LimitSpec(90, 4)), clock(NOW));
        repo.saveDailyLimit("com.a", 120, clock(NOW));
        RuleSpec rule = repo.get("com.a");
        assertEquals(2, rule.limits().size());
        assertEquals(new LimitSpec(20, 1), rule.limits().get(0));
        assertEquals(new LimitSpec(120, 24), rule.limits().get(1));
    }

    @Test
    public void quitarElLimiteDiarioConservaElDeTramoYBorraLaReglaSiNoQuedaNinguno() {
        repo.save(RuleSpec.of("com.a", new LimitSpec(20, 1), new LimitSpec(60, 24)), clock(NOW));
        repo.removeDailyLimit("com.a");
        assertEquals(1, repo.get("com.a").limits().size());
        assertEquals(new LimitSpec(20, 1), repo.get("com.a").limits().get(0));

        repo.saveDailyLimit("com.b", 60, clock(NOW));
        repo.recordPause("com.b", 60, 24, NOW, NOW + 3_600_000L);
        repo.removeDailyLimit("com.b");
        assertNull(repo.get("com.b"));
        assertTrue(dao.limits.stream().noneMatch(l -> l.target.equals("com.b")));
        // su pausa acaba con ella
        assertNull(repo.currentPause("com.b", NOW + 1));
        // quitar donde no hay nada no falla
        repo.removeDailyLimit("com.zzz");
    }

    @Test
    public void limiteDiarioSeLee() {
        repo.saveDailyLimit("com.a", 60, clock(NOW));
        repo.save(RuleSpec.of("com.b", new LimitSpec(20, 1)), clock(NOW));
        repo.save(RuleSpec.of("com.c", new LimitSpec(20, 1), new LimitSpec(45, 24)), clock(NOW + 5));
        repo.save(RuleSpec.of("com.off", new LimitSpec(30, 24)).withEnabled(false), clock(NOW));
        repo.save(RuleSpec.of(RuleSpec.PHONE, new LimitSpec(180, 24)), clock(NOW));

        assertEquals(60, repo.dailyLimitOf("com.a"));
        assertEquals(0, repo.dailyLimitOf("com.b"));
        assertEquals(45, repo.dailyLimitOf("com.c"));
        assertEquals(0, repo.dailyLimitOf("com.nada"));
        assertEquals(RuleSpec.DEFAULT_WARN_MINUTES, repo.warnBeforeMinutes("com.nada"));

        // solo reglas de app encendidas con limite de 24 h, con su fecha de inicio
        List<DailyLimit> limits = repo.getDailyLimits();
        assertEquals(2, limits.size());
        DailyLimit a = null;
        DailyLimit c = null;
        for (DailyLimit l : limits) {
            if (l.target().equals("com.a")) a = l;
            if (l.target().equals("com.c")) c = l;
        }
        assertNotNull(a);
        assertNotNull(c);
        assertEquals(60, a.minutes());
        assertEquals(NOW, a.sinceMillis());
        assertEquals(45, c.minutes());
        assertEquals(NOW + 5, c.sinceMillis());
        assertFalse(limits.stream().anyMatch(l -> l.target().equals(RuleSpec.PHONE)));
    }

    @Test
    public void unLimiteDiarioInvalidoNoEscribeNada() {
        assertFalse(repo.saveDailyLimit("com.a", 2, clock(NOW)).isValid());
        assertNull(repo.get("com.a"));
        repo.saveDailyLimit("com.a", 60, clock(NOW));
        assertFalse(repo.saveDailyLimit("com.a", 1500, clock(NOW)).isValid());
        assertEquals(60, repo.dailyLimitOf("com.a"));
    }
}
