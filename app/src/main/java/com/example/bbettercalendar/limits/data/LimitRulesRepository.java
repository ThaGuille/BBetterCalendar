package com.example.bbettercalendar.limits.data;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.LimitSpec;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.RuleValidator;
import com.example.bbettercalendar.projects.TransactionRunner;

import java.util.ArrayList;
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
        });
        return result;
    }

    /** Igual que {@link #save(RuleSpec, LimitClock)} con el reloj vigente. */
    public RuleValidator.Result save(RuleSpec rule) {
        return save(rule, LimitClocks.current());
    }

    /** Borra la regla y sus limites. Una pausa en curso se mantiene (D-B12). */
    public void delete(String target) {
        transaction.run(() -> {
            dao.deleteLimits(target);
            dao.deleteRule(target);
        });
    }

    /** Registra una pausa: una fila cada vez que una regla entra en pausa. */
    public void recordPause(String target, int minutes, int periodHours, long startedAtMillis,
                            long releaseAtMillis) {
        LimitPauseEntity p = new LimitPauseEntity();
        p.target = target;
        p.minutes = minutes;
        p.periodHours = periodHours;
        p.startedAtMillis = startedAtMillis;
        p.releaseAtMillis = releaseAtMillis;
        dao.insertPause(p);
    }

    /** Pausa en curso del ambito (la que vuelve mas tarde) o null si no hay ninguna. */
    public LimitPauseEntity currentPause(String target, long nowMillis) {
        return dao.getActivePause(target, nowMillis);
    }

    /** Numero de pausas guardadas de un ambito (recuento de la portada). */
    public int pauseCount(String target) {
        return dao.countPauses(target);
    }

    /** Pausas de un ambito que empezaron en o despues de fromMillis (las de hoy, para la portada). */
    public int pauseCountSince(String target, long fromMillis) {
        return dao.countPausesSince(target, fromMillis);
    }

    /** Purga las pausas cuya hora de vuelta es de hace mas de 90 dias. */
    public void purgeOldPauses(long nowMillis) {
        dao.deletePausesReleasedBefore(nowMillis - PAUSE_RETENTION_DAYS * 24L * 3_600_000L);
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
