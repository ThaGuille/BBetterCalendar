package com.example.bbettercalendar.limits.data;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import com.example.bbettercalendar.limits.DailyLimit;
import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.LimitEvaluator;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.RuleValidator;
import com.example.bbettercalendar.projects.TransactionRunner;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Unica puerta a limit_rule, usage_limit y limit_pause (contrato de bloqueo por tramos). Los metodos
 * sincronos se llaman desde un ExecutorService (regla #3); {@link #observeAll()} es un LiveData.
 */
@Singleton
public class LimitRulesRepository {

    /** Pausas de mas de estos dias se purgan. */
    public static final int PAUSE_RETENTION_DAYS = 90;

    private final LimitRulesDao dao;
    private final TransactionRunner transaction;

    @Inject
    public LimitRulesRepository(LimitRulesDao dao, TransactionRunner transaction) {
        this.dao = dao;
        this.transaction = transaction;
    }

    /** Reglas con sus limites. */
    public List<RuleSpec> getAll() {
        return assemble(dao.getRules(), dao.getAllLimits());
    }

    /** Regla de un ambito, o null si no existe. */
    public RuleSpec get(String target) {
        LimitRuleEntity rule = dao.getRule(target);
        if (rule == null) return null;
        return toSpec(rule, dao.getLimits(target));
    }

    /** Observa todas las reglas con sus limites (se vuelve a emitir al cambiar cualquiera de las tablas). */
    public LiveData<List<RuleSpec>> observeAll() {
        final LiveData<List<LimitRuleEntity>> rules = dao.observeRules();
        final LiveData<List<UsageLimitEntity>> limits = dao.observeLimits();
        final MediatorLiveData<List<RuleSpec>> out = new MediatorLiveData<>();
        Runnable combine = () -> {
            List<LimitRuleEntity> r = rules.getValue();
            List<UsageLimitEntity> l = limits.getValue();
            if (r != null && l != null) out.setValue(assemble(r, l));
        };
        out.addSource(rules, v -> combine.run());
        out.addSource(limits, v -> combine.run());
        return out;
    }

    /**
     * Guarda la regla (y sus limites, en una transaccion) si la validacion de tramos la acepta; si no, no
     * escribe nada. Conserva createdAtMillis de una regla que ya existia. Hilo de fondo.
     */
    public RuleValidator.Result save(RuleSpec rule, LimitClock clock) {
        RuleValidator.Result result = RuleValidator.validate(rule.limits());
        if (!result.isValid()) return result;
        write(rule, clock);
        return result;
    }

    /**
     * SOLO para los ganchos de depuracion por adb (P-06): igual que {@link #save(RuleSpec)} pero admite
     * limites de menos de 5 minutos, para poder probar el cierre con una regla de 1 minuto. El resto de
     * validaciones se mantienen.
     */
    public java.util.Set<RuleValidator.Error> saveAllowingShort(RuleSpec rule) {
        java.util.Set<RuleValidator.Error> rest =
                new java.util.HashSet<>(RuleValidator.validate(rule.limits()).errors());
        rest.remove(RuleValidator.Error.MINUTES_TOO_LOW);
        if (rest.isEmpty()) write(rule, LimitClocks.current());
        return rest;
    }

    private void write(RuleSpec rule, LimitClock clock) {
        final long now = clock.nowMillis();
        transaction.run(() -> {
            LimitRuleEntity existing = dao.getRule(rule.target());
            LimitRuleEntity e = new LimitRuleEntity();
            e.target = rule.target();
            e.enabled = rule.enabled();
            e.warnBeforeMinutes = rule.warnBeforeMinutes();
            e.daysMask = rule.daysMask();
            e.startMinute = rule.startMinute();
            e.endMinute = rule.endMinute();
            e.createdAtMillis = existing != null ? existing.createdAtMillis : now;
            dao.upsertRule(e);
            dao.deleteLimits(rule.target());
            for (LimitSpec l : rule.limits()) {
                UsageLimitEntity u = new UsageLimitEntity();
                u.target = rule.target();
                u.minutes = l.minutes();
                u.periodHours = l.periodHours();
                dao.insertLimit(u);
            }
            endBrokenPauses(rule.target(), rule, clock, rule.enabled()
                    ? LimitPauseEntity.END_RULE_EDITED : LimitPauseEntity.END_RULE_OFF);
        });
    }

    // Corta las pausas en curso que la regla ya no sostiene (null = regla quitada). Dentro de la transaccion.
    private void endBrokenPauses(String target, RuleSpec rule, LimitClock clock, int reason) {
        long now = clock.nowMillis();
        LimitEvaluator evaluator = new LimitEvaluator(clock);
        for (LimitPauseEntity p : dao.getActivePauses(now)) {
            if (p.target.equals(target) && !evaluator.holdsPause(rule, p.minutes, p.periodHours)) {
                dao.endPause(p.id, now, reason);
            }
        }
    }

    /** Igual que {@link #save(RuleSpec, LimitClock)} con el reloj vigente. */
    public RuleValidator.Result save(RuleSpec rule) {
        return save(rule, LimitClocks.current());
    }

    /** Borra la regla y sus limites, y corta su pausa si la hay (queda registrada como cortada). */
    public void delete(String target) {
        transaction.run(() -> {
            dao.deleteLimits(target);
            dao.deleteRule(target);
            endBrokenPauses(target, null, LimitClocks.current(), LimitPauseEntity.END_RULE_REMOVED);
        });
    }

    /**
     * Registra una pausa: una fila cada vez que una regla entra en pausa. No escribe nada si la regla
     * guardada ya no la pide: el motor pudo decidir con las reglas de justo antes de un cambio, y esa fila
     * dejaria la app en pausa sin regla.
     */
    public void recordPause(String target, int minutes, int periodHours, long startedAtMillis,
                            long releaseAtMillis) {
        LimitPauseEntity p = new LimitPauseEntity();
        p.target = target;
        p.minutes = minutes;
        p.periodHours = periodHours;
        p.startedAtMillis = startedAtMillis;
        p.releaseAtMillis = releaseAtMillis;
        transaction.run(() -> {
            if (new LimitEvaluator(LimitClocks.current()).holdsPause(get(target), minutes, periodHours)) {
                dao.insertPause(p);
            }
        });
    }

    /** Pausa en curso del ambito (la que vuelve mas tarde) o null si no hay ninguna. */
    public LimitPauseEntity currentPause(String target, long nowMillis) {
        return dao.getActivePause(target, nowMillis);
    }

    /** Todas las pausas en curso, la que vuelve mas tarde al final (una app puede tener varias filas). */
    public List<LimitPauseEntity> currentPauses(long nowMillis) {
        return dao.getActivePauses(nowMillis);
    }

    /** Numero de pausas guardadas de un ambito (recuento de la portada). */
    public int pauseCount(String target) {
        return dao.countPauses(target);
    }

    /** Pausas de un ambito que empezaron en o despues de fromMillis (las de hoy, para la portada). */
    public int pauseCountSince(String target, long fromMillis) {
        return dao.countPausesSince(target, fromMillis);
    }

    /** Purga las pausas cuya hora de vuelta es de hace mas de 90 dias, salvo las que corto el usuario. */
    public void purgeOldPauses(long nowMillis) {
        dao.deletePausesReleasedBefore(nowMillis - PAUSE_RETENTION_DAYS * 24L * 3_600_000L);
    }

    /** Periodo del limite diario (el dia entero). */
    public static final int DAILY_PERIOD_HOURS = 24;

    /**
     * Limites diarios (limite de 24 h) de las reglas de app encendidas, con su fecha de inicio. Es lo que
     * leen las pantallas de Tiempo de pantalla y Progreso. Hilo de fondo.
     */
    public List<DailyLimit> getDailyLimits() {
        List<DailyLimit> out = new ArrayList<>();
        List<UsageLimitEntity> limits = dao.getAllLimits();
        for (LimitRuleEntity r : dao.getRules()) {
            if (RuleSpec.PHONE.equals(r.target) || !r.enabled) continue;
            for (UsageLimitEntity l : limits) {
                if (r.target.equals(l.target) && l.periodHours == DAILY_PERIOD_HOURS && l.minutes > 0) {
                    out.add(new DailyLimit(r.target, l.minutes, r.createdAtMillis));
                }
            }
        }
        return out;
    }

    /** Minutos del limite diario de un ambito, 0 si no tiene. Hilo de fondo. */
    public int dailyLimitOf(String target) {
        RuleSpec rule = get(target);
        if (rule == null) return 0;
        for (LimitSpec l : rule.limits()) {
            if (l.periodHours() == DAILY_PERIOD_HOURS) return l.minutes();
        }
        return 0;
    }

    /**
     * Guarda el limite diario como limite de 24 horas de la regla del ambito. Sin regla la crea (encendida,
     * todos los dias y todo el dia, aviso por defecto); con un limite de 24 h lo cambia; con un hueco lo
     * suma; con dos limites que no son diarios sustituye el de tramo mas largo (D-B03 / d3). Devuelve la
     * validacion; si no es valida no escribe nada.
     */
    public RuleValidator.Result saveDailyLimit(String target, int minutes, LimitClock clock) {
        RuleSpec rule = get(target);
        LimitSpec daily = new LimitSpec(minutes, DAILY_PERIOD_HOURS);
        if (rule == null) {
            return save(RuleSpec.of(target, daily), clock);
        }
        List<LimitSpec> limits = new ArrayList<>(rule.limits());
        int daily24 = -1;
        int longest = -1;
        for (int i = 0; i < limits.size(); i++) {
            if (limits.get(i).periodHours() == DAILY_PERIOD_HOURS) daily24 = i;
            if (longest < 0 || limits.get(i).periodHours() > limits.get(longest).periodHours()) longest = i;
        }
        if (daily24 >= 0) {
            limits.set(daily24, daily);
        } else if (limits.size() < RuleValidator.MAX_LIMITS) {
            limits.add(daily);
        } else {
            limits.set(longest, daily);
        }
        return save(new RuleSpec(target, rule.enabled(), limits, rule.daysMask(), rule.startMinute(),
                rule.endMinute(), rule.warnBeforeMinutes()), clock);
    }

    /**
     * Primer limite de un ambito desde la bienvenida. Si ya tiene regla no se le cambia nada (podria aflojarla):
     * solo se enciende. Si no, la crea con ese limite diario.
     */
    public RuleValidator.Result startDailyLimit(String target, int minutes, LimitClock clock) {
        RuleSpec rule = get(target);
        return rule == null ? saveDailyLimit(target, minutes, clock) : save(rule.withEnabled(true), clock);
    }

    /**
     * Quita el limite diario del ambito, y con el su pausa. Si la regla se queda sin limites se borra
     * (d4). Sin limite diario no hace nada.
     */
    public void removeDailyLimit(String target) {
        RuleSpec rule = get(target);
        if (rule == null) return;
        List<LimitSpec> limits = new ArrayList<>(rule.limits());
        boolean removed = false;
        for (Iterator<LimitSpec> it = limits.iterator(); it.hasNext(); ) {
            if (it.next().periodHours() == DAILY_PERIOD_HOURS) {
                it.remove();
                removed = true;
            }
        }
        if (!removed) return;
        if (limits.isEmpty()) {
            delete(target);
        } else {
            save(new RuleSpec(target, rule.enabled(), limits, rule.daysMask(), rule.startMinute(),
                    rule.endMinute(), rule.warnBeforeMinutes()));
        }
    }

    /** Cambia el aviso previo de la regla del ambito; sin regla no hay donde guardarlo. */
    public void setWarnBefore(String target, int minutes) {
        RuleSpec rule = get(target);
        if (rule == null) return;
        save(new RuleSpec(target, rule.enabled(), rule.limits(), rule.daysMask(), rule.startMinute(),
                rule.endMinute(), minutes));
    }

    /** Aviso previo de la regla del ambito, o el de por defecto si no hay regla. */
    public int warnBeforeMinutes(String target) {
        RuleSpec rule = get(target);
        return rule == null ? RuleSpec.DEFAULT_WARN_MINUTES : rule.warnBeforeMinutes();
    }

    /** Borra todas las pausas guardadas (los escenarios de depuracion empiezan sin pausas). */
    public void clearPauses() {
        dao.deleteAllPauses();
    }

    private static List<RuleSpec> assemble(List<LimitRuleEntity> rules, List<UsageLimitEntity> limits) {
        List<RuleSpec> out = new ArrayList<>();
        for (LimitRuleEntity r : rules) {
            List<UsageLimitEntity> own = new ArrayList<>();
            for (UsageLimitEntity l : limits) {
                if (r.target.equals(l.target)) own.add(l);
            }
            out.add(toSpec(r, own));
        }
        return out;
    }

    private static RuleSpec toSpec(LimitRuleEntity r, List<UsageLimitEntity> limits) {
        List<LimitSpec> specs = new ArrayList<>();
        for (UsageLimitEntity l : limits) specs.add(new LimitSpec(l.minutes, l.periodHours));
        return new RuleSpec(r.target, r.enabled, specs, r.daysMask, r.startMinute, r.endMinute,
                r.warnBeforeMinutes);
    }
}
