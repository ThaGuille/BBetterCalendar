package com.example.bbettercalendar.limits.data;

import com.example.bbettercalendar.limits.LimitClocks;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.lifecycle.LiveData;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.RuleValidator;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Repositorio de reglas con un DAO falso en memoria: validacion de tramos, pausas y purga. */
public class LimitRulesRepositoryTest {

    private static final long DAY = 24L * 3_600_000L;
    private static final long NOW = 1_800_000_000_000L;

    private static LimitClock clock(final long now) {
        return new LimitClock() {
            @Override public long nowMillis() { return now; }
            @Override public java.time.ZoneId zone() { return java.time.ZoneId.of("Europe/Madrid"); }
        };
    }

    private FakeDao dao;
    private LimitRulesRepository repo;

    @Before
    public void setUp() {
        dao = new FakeDao();
        repo = new LimitRulesRepository(dao, Runnable::run);
        LimitClocks.override(clock(NOW));
    }

    @After
    public void tearDown() {
        LimitClocks.reset();
    }

    @Test
    public void guardaUnaReglaValidaYLaLee() {
        RuleValidator.Result r = repo.save(RuleSpec.of("com.a", new LimitSpec(20, 1), new LimitSpec(90, 4)),
                clock(NOW));
        assertTrue(r.isValid());
        RuleSpec read = repo.get("com.a");
        assertNotNull(read);
        assertEquals(2, read.limits().size());
        assertEquals(new LimitSpec(20, 1), read.limits().get(0));
        assertEquals(new LimitSpec(90, 4), read.limits().get(1));
        assertEquals(1, repo.getAll().size());
    }

    @Test
    public void bienvenida_sinRegla_laCrea() {
        assertTrue(repo.startDailyLimit("com.a", 30, clock(NOW)).isValid());
        assertEquals(new LimitSpec(30, 24), repo.get("com.a").limits().get(0));
        assertTrue(repo.get("com.a").enabled());
    }

    @Test
    public void bienvenida_conRegla_noLaAfloja_soloLaEnciende() {
        repo.save(RuleSpec.of("com.a", new LimitSpec(10, 24)).withEnabled(false), clock(NOW));
        assertTrue(repo.startDailyLimit("com.a", 30, clock(NOW)).isValid());
        assertEquals(1, repo.get("com.a").limits().size());
        assertEquals(new LimitSpec(10, 24), repo.get("com.a").limits().get(0));
        assertTrue(repo.get("com.a").enabled());
    }

    @Test
    public void rechazaTercerLimiteSuperaMaximoDos() {
        RuleValidator.Result r = repo.save(RuleSpec.of("com.a", new LimitSpec(10, 1), new LimitSpec(30, 2),
                new LimitSpec(60, 4)), clock(NOW));
        assertFalse(r.isValid());
        assertTrue(r.errors().contains(RuleValidator.Error.TOO_MANY_LIMITS));
        assertNull(repo.get("com.a"));
        assertTrue(dao.limits.isEmpty());
    }

    @Test
    public void rechazaDosLimitesConPeriodosDistintosIguales() {
        RuleValidator.Result r = repo.save(RuleSpec.of("com.a", new LimitSpec(10, 2), new LimitSpec(30, 2)),
                clock(NOW));
        assertFalse(r.isValid());
        assertTrue(r.errors().contains(RuleValidator.Error.DUPLICATE_PERIOD));
        assertNull(repo.get("com.a"));
    }

    @Test
    public void aceptaPeriodosDistintos() {
        assertTrue(repo.save(RuleSpec.of("com.a", new LimitSpec(10, 2), new LimitSpec(30, 3)),
                clock(NOW)).isValid());
    }

    @Test
    public void rechazaMinutosFueraDeRango() {
        RuleValidator.Result low = repo.save(RuleSpec.of("com.a", new LimitSpec(4, 1)), clock(NOW));
        assertTrue(low.errors().contains(RuleValidator.Error.MINUTES_TOO_LOW));
        RuleValidator.Result high = repo.save(RuleSpec.of("com.a", new LimitSpec(56, 1)), clock(NOW));
        assertTrue(high.errors().contains(RuleValidator.Error.MINUTES_TOO_HIGH));
        assertNull(repo.get("com.a"));
        // los extremos validos pasan: 5 y tramo - 5
        assertTrue(repo.save(RuleSpec.of("com.a", new LimitSpec(55, 1)), clock(NOW)).isValid());
        assertTrue(repo.save(RuleSpec.of("com.b", new LimitSpec(5, 1)), clock(NOW)).isValid());
    }

    @Test
    public void unGuardadoInvalidoNoPisaLaReglaAnterior() {
        repo.save(RuleSpec.of("com.a", new LimitSpec(20, 1)), clock(NOW));
        repo.save(RuleSpec.of("com.a", new LimitSpec(2, 1)), clock(NOW + 1));
        assertEquals(new LimitSpec(20, 1), repo.get("com.a").limits().get(0));
    }

    @Test
    public void reguardarSustituyeLimitesYConservaLaFechaDeCreacion() {
        repo.save(RuleSpec.of("com.a", new LimitSpec(20, 1), new LimitSpec(90, 4)), clock(NOW));
        repo.save(RuleSpec.of("com.a", new LimitSpec(45, 24)), clock(NOW + DAY));
        RuleSpec read = repo.get("com.a");
        assertEquals(1, read.limits().size());
        assertEquals(new LimitSpec(45, 24), read.limits().get(0));
        assertEquals(NOW, dao.getRule("com.a").createdAtMillis);
    }

    @Test
    public void borrarQuitaReglaYLimitesYCortaLaPausaDejandolaRegistrada() {
        paused("com.a", 20, 1, NOW + 3_600_000L);
        paused("com.b", 20, 1, NOW + 3_600_000L);
        repo.delete("com.a");
        assertNull(repo.get("com.a"));
        assertNull(repo.currentPause("com.a", NOW + 1));
        assertNotNull(repo.currentPause("com.b", NOW + 1)); // la de otra app no se toca
        LimitPauseEntity cut = dao.pauses.get(0);
        assertEquals(LimitPauseEntity.END_RULE_REMOVED, cut.endReason);
        assertEquals(NOW, cut.endedAtMillis);
        assertEquals(NOW + 3_600_000L, cut.releaseAtMillis); // se sabe cuanto le quedaba
        repo.purgeOldPauses(NOW + 200 * DAY);
        assertEquals(1, repo.pauseCount("com.a")); // el registro no se purga
        assertEquals(0, repo.pauseCount("com.b"));
    }

    @Test
    public void subirElLimiteCortaLaPausaYBajarloNo() {
        paused("com.a", 20, 1, NOW + 3_600_000L);
        repo.save(RuleSpec.of("com.a", new LimitSpec(10, 1)), clock(NOW));
        assertNotNull(repo.currentPause("com.a", NOW + 1));
        repo.save(RuleSpec.of("com.a", new LimitSpec(30, 1)), clock(NOW));
        assertNull(repo.currentPause("com.a", NOW + 1));
        assertEquals(LimitPauseEntity.END_RULE_EDITED, dao.pauses.get(0).endReason);
    }

    @Test
    public void apagarLaReglaDelMovilCortaSuPausa() {
        paused(RuleSpec.PHONE, 30, 1, NOW + 3_600_000L);
        repo.save(repo.get(RuleSpec.PHONE).withEnabled(false), clock(NOW));
        assertNull(repo.currentPause(RuleSpec.PHONE, NOW + 1));
        assertEquals(LimitPauseEntity.END_RULE_OFF, dao.pauses.get(0).endReason);
    }

    // El motor puede decidir con las reglas de justo antes del cambio y guardar la pausa despues.
    @Test
    public void noGuardaUnaPausaQueLaReglaYaNoPide() {
        repo.recordPause("com.a", 20, 1, NOW, NOW + 3_600_000L);
        assertNull(repo.currentPause("com.a", NOW + 1));
        repo.save(RuleSpec.of("com.a", new LimitSpec(30, 1)), clock(NOW));
        repo.recordPause("com.a", 20, 1, NOW, NOW + 3_600_000L);
        assertNull(repo.currentPause("com.a", NOW + 1));
    }

    private void paused(String target, int minutes, int periodHours, long releaseAt) {
        repo.save(RuleSpec.of(target, new LimitSpec(minutes, periodHours)), clock(NOW));
        repo.recordPause(target, minutes, periodHours, NOW, releaseAt);
        assertNotNull(repo.currentPause(target, NOW + 1));
    }

    @Test
    public void guardaApagadaYConservaHorarioYDias() {
        RuleSpec rule = RuleSpec.of("@phone", new LimitSpec(30, 1)).withEnabled(false)
                .withSchedule(31, 480, 1200);
        repo.save(rule, clock(NOW));
        RuleSpec read = repo.get("@phone");
        assertFalse(read.enabled());
        assertEquals(31, read.daysMask());
        assertEquals(480, read.startMinute());
        assertEquals(1200, read.endMinute());
    }

    @Test
    public void pausaEnCursoSoloMientrasNoPaseLaHoraDeVuelta() {
        repo.save(RuleSpec.of("com.a", new LimitSpec(20, 1)), clock(NOW));
        repo.recordPause("com.a", 20, 1, NOW, NOW + 3_600_000L);
        LimitPauseEntity p = repo.currentPause("com.a", NOW + 10);
        assertNotNull(p);
        assertEquals(NOW + 3_600_000L, p.releaseAtMillis);
        assertNull(repo.currentPause("com.a", NOW + 3_600_000L));
        assertNull(repo.currentPause("com.b", NOW + 10));
    }

    @Test
    public void pausaEnCursoDevuelveLaQueVuelveMasTarde() {
        repo.save(RuleSpec.of("com.a", new LimitSpec(20, 1), new LimitSpec(60, 4)), clock(NOW));
        repo.recordPause("com.a", 20, 1, NOW, NOW + 3_600_000L);
        repo.recordPause("com.a", 60, 4, NOW, NOW + 4 * 3_600_000L);
        assertEquals(NOW + 4 * 3_600_000L, repo.currentPause("com.a", NOW + 1).releaseAtMillis);
    }

    @Test
    public void purgaPausasDeMasDeNoventaDias() {
        repo.save(RuleSpec.of("com.a", new LimitSpec(20, 1)), clock(NOW));
        repo.recordPause("com.a", 20, 1, NOW - 100 * DAY, NOW - 100 * DAY + 3_600_000L);
        repo.recordPause("com.a", 20, 1, NOW - 89 * DAY, NOW - 89 * DAY + 3_600_000L);
        repo.recordPause("com.a", 20, 1, NOW - 91 * DAY, NOW - 91 * DAY + 3_600_000L);
        repo.purgeOldPauses(NOW);
        assertEquals(1, repo.pauseCount("com.a"));
    }

    private static final class FakeDao implements LimitRulesDao {
        final List<LimitRuleEntity> rules = new ArrayList<>();
        final List<UsageLimitEntity> limits = new ArrayList<>();
        final List<LimitPauseEntity> pauses = new ArrayList<>();
        int nextId = 1;

        @Override public List<LimitRuleEntity> getRules() { return new ArrayList<>(rules); }

        @Override public LimitRuleEntity getRule(String target) {
            for (LimitRuleEntity r : rules) if (r.target.equals(target)) return r;
            return null;
        }

        @Override public List<UsageLimitEntity> getAllLimits() { return new ArrayList<>(limits); }

        @Override public List<UsageLimitEntity> getLimits(String target) {
            List<UsageLimitEntity> out = new ArrayList<>();
            for (UsageLimitEntity l : limits) if (l.target.equals(target)) out.add(l);
            out.sort((a, b) -> Integer.compare(a.periodHours, b.periodHours));
            return out;
        }

        @Override public LiveData<List<LimitRuleEntity>> observeRules() { return null; }

        @Override public LiveData<List<UsageLimitEntity>> observeLimits() { return null; }

        @Override public void upsertRule(LimitRuleEntity rule) {
            for (Iterator<LimitRuleEntity> it = rules.iterator(); it.hasNext(); ) {
                if (it.next().target.equals(rule.target)) it.remove();
            }
            rules.add(rule);
        }

        @Override public void insertLimit(UsageLimitEntity limit) {
            for (UsageLimitEntity l : limits) {
                if (l.target.equals(limit.target) && l.periodHours == limit.periodHours) {
                    throw new IllegalStateException("UNIQUE target+periodHours");
                }
            }
            limit.id = nextId++;
            limits.add(limit);
        }

        @Override public void deleteLimits(String target) {
            limits.removeIf(l -> l.target.equals(target));
        }

        @Override public void deleteRule(String target) {
            rules.removeIf(r -> r.target.equals(target));
        }

        @Override public void insertPause(LimitPauseEntity pause) {
            pause.id = nextId++;
            pauses.add(pause);
        }

        @Override public LimitPauseEntity getActivePause(String target, long nowMillis) {
            LimitPauseEntity best = null;
            for (LimitPauseEntity p : pauses) {
                if (p.target.equals(target) && p.releaseAtMillis > nowMillis && p.endedAtMillis == 0
                        && (best == null || p.releaseAtMillis > best.releaseAtMillis)) best = p;
            }
            return best;
        }

        @Override public List<LimitPauseEntity> getActivePauses(long nowMillis) {
            List<LimitPauseEntity> out = new ArrayList<>();
            for (LimitPauseEntity p : pauses) if (p.releaseAtMillis > nowMillis && p.endedAtMillis == 0) out.add(p);
            out.sort((a, b) -> Long.compare(a.releaseAtMillis, b.releaseAtMillis));
            return out;
        }

        @Override public void endPause(int id, long nowMillis, int reason) {
            for (LimitPauseEntity p : pauses) {
                if (p.id == id) {
                    p.endedAtMillis = nowMillis;
                    p.endReason = reason;
                }
            }
        }

        @Override public void deleteAllPauses() { pauses.clear(); }

        @Override public void deletePausesReleasedBefore(long beforeMillis) {
            pauses.removeIf(p -> p.releaseAtMillis < beforeMillis && p.endReason == 0);
        }

        @Override public int countPauses(String target) {
            int n = 0;
            for (LimitPauseEntity p : pauses) if (p.target.equals(target)) n++;
            return n;
        }

        @Override public int countPausesSince(String target, long fromMillis) {
            int n = 0;
            for (LimitPauseEntity p : pauses) {
                if (p.target.equals(target) && p.startedAtMillis >= fromMillis) n++;
            }
            return n;
        }
    }
}
