package com.example.bbettercalendar.limits.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/**
 * DAO de limit_rule, usage_limit y limit_pause. Solo lo usa {@link LimitRulesRepository}: nadie mas
 * toca estas tablas. Los metodos sincronos van fuera del hilo principal (regla #3).
 */
@Dao
public interface LimitRulesDao {

    @Query("SELECT * FROM limit_rule ORDER BY createdAtMillis, target")
    List<LimitRuleEntity> getRules();

    @Query("SELECT * FROM limit_rule WHERE target = :target")
    LimitRuleEntity getRule(String target);

    @Query("SELECT * FROM usage_limit ORDER BY target, periodHours")
    List<UsageLimitEntity> getAllLimits();

    @Query("SELECT * FROM usage_limit WHERE target = :target ORDER BY periodHours")
    List<UsageLimitEntity> getLimits(String target);

    @Query("SELECT * FROM limit_rule ORDER BY createdAtMillis, target")
    LiveData<List<LimitRuleEntity>> observeRules();

    @Query("SELECT * FROM usage_limit ORDER BY target, periodHours")
    LiveData<List<UsageLimitEntity>> observeLimits();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertRule(LimitRuleEntity rule);

    @Insert
    void insertLimit(UsageLimitEntity limit);

    @Query("DELETE FROM usage_limit WHERE target = :target")
    void deleteLimits(String target);

    @Query("DELETE FROM limit_rule WHERE target = :target")
    void deleteRule(String target);

    @Insert
    void insertPause(LimitPauseEntity pause);

    /** Pausa en curso de un ambito: ni ha llegado su hora ni se ha cortado (la que vuelve mas tarde). */
    @Query("SELECT * FROM limit_pause WHERE target = :target AND releaseAtMillis > :nowMillis "
            + "AND endedAtMillis = 0 "
            + "ORDER BY releaseAtMillis DESC LIMIT 1")
    LimitPauseEntity getActivePause(String target, long nowMillis);

    /** Todas las pausas en curso; la que vuelve mas tarde de cada ambito va la ultima. */
    @Query("SELECT * FROM limit_pause WHERE releaseAtMillis > :now AND endedAtMillis = 0 "
            + "ORDER BY releaseAtMillis ASC")
    List<LimitPauseEntity> getActivePauses(long now);

    /** El usuario corta una pausa cambiando su regla: la fila se queda como registro. */
    @Query("UPDATE limit_pause SET endedAtMillis = :nowMillis, endReason = :reason WHERE id = :id")
    void endPause(int id, long nowMillis, int reason);

    /** Las que corto el usuario (endReason distinto de 0) se conservan. */
    @Query("DELETE FROM limit_pause WHERE releaseAtMillis < :beforeMillis AND endReason = 0")
    void deletePausesReleasedBefore(long beforeMillis);

    @Query("DELETE FROM limit_pause")
    void deleteAllPauses();

    @Query("SELECT COUNT(*) FROM limit_pause WHERE target = :target")
    int countPauses(String target);

    /** Pausas de un ambito que empezaron en o despues de fromMillis (p. ej. las de hoy). */
    @Query("SELECT COUNT(*) FROM limit_pause WHERE target = :target AND startedAtMillis >= :fromMillis")
    int countPausesSince(String target, long fromMillis);
}
