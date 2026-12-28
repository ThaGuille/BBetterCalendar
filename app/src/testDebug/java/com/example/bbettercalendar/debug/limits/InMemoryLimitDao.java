package com.example.bbettercalendar.debug.limits;

import androidx.lifecycle.LiveData;

import com.example.bbettercalendar.limits.data.LimitPauseEntity;
import com.example.bbettercalendar.limits.data.LimitRuleEntity;
import com.example.bbettercalendar.limits.data.LimitRulesDao;
import com.example.bbettercalendar.limits.data.UsageLimitEntity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** DAO de reglas en memoria para los tests JVM de debug (mismo comportamiento que el de Room). */
final class InMemoryLimitDao implements LimitRulesDao {
    final List<LimitRuleEntity> rules = new ArrayList<>();
    final List<UsageLimitEntity> limits = new ArrayList<>();
    final List<LimitPauseEntity> pauses = new ArrayList<>();
    private int nextId = 1;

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
