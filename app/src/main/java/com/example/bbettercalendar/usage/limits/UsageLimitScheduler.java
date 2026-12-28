package com.example.bbettercalendar.usage.limits;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import com.example.bbettercalendar.blocking.ExemptPackages;
import com.example.bbettercalendar.limits.LimitClock;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.RuleSpec;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;

import java.util.List;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

// Arma/desarma el chequeo periódico de límites: una única alarma global auto-reprogramable, igual
// patrón que EventReminderScheduler (exact-with-inexact-fallback). Sólo se arma mientras haya alguna
// regla encendida con límites. Cada tick deja armado el siguiente para cuando pueda haber algo nuevo que
// avisar (LimitWarnPlanner.Plan); sin conocer el uso, como mucho dentro de 5 min.
// La alarma NO despierta el móvil (RTC, no RTC_WAKEUP): el uso solo crece con la pantalla encendida, y
// una alarma vencida mientras dormía llega en cuanto se despierta. Es "AndAllowWhileIdle": sin esa marca
// el ahorro de batería y la cuota por uso de la app (standby) la aplazan también con la pantalla encendida.
@Singleton
public class UsageLimitScheduler {

    private static final String TAG = "UsageLimitScheduler";
    private static final int REQUEST_CODE = 1;

    private static final String PREFS_NAME = "usage_limit_scheduler";
    private static final String KEY_NEXT_TRIGGER_AT = "next_trigger_at";

    // Leer, comparar y escribir el trigger va junto: arm() y el tick corren en hilos distintos, y hay
    // más de una instancia (DBMigration y ProgressViewModel crean la suya), por eso es de clase.
    private static final Object LOCK = new Object();

    private final Context appContext;
    private final AlarmManager alarmManager;
    private final LimitRulesRepository rules;
    private final SharedPreferences prefs;

    @Inject
    public UsageLimitScheduler(@ApplicationContext Context context, AlarmManager alarmManager,
                                LimitRulesRepository rules) {
        this.appContext = context;
        this.alarmManager = alarmManager;
        this.rules = rules;
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Borra el trigger guardado (obsoleto tras reinicio / actualización / cambio de hora) y rearma. */
    public void forceRearm() {
        prefs.edit().remove(KEY_NEXT_TRIGGER_AT).apply();
        arm();
    }

    // Reevalúa si hace falta seguir armado. Llamar tras cualquier cambio de límites, en el
    // arranque de la app y tras el boot; el propio receiver la vuelve a llamar en cada disparo.
    // Idempotente vía KEY_NEXT_TRIGGER_AT (no vía PendingIntent.FLAG_NO_CREATE: el registro de un
    // PendingIntent sobrevive a que la alarma dispare, así que esa comprobación daría siempre
    // "ya armado" tras el primer tick y dejaría de reprogramar para siempre). Sólo adelanta: un
    // trigger futuro ya guardado que llegue antes se queda — evita que llamadas frecuentes (p.ej.
    // ProgressFragment.onResume()) pospongan el chequeo indefinidamente y salten la ventana de aviso.
    // Uno más lejano (el tick lo calculó con las reglas de entonces) se adelanta al sondeo de 5 min.
    public void arm() {
        List<RuleSpec> watched = LimitWarnPlanner.watched(rules.getAll(), neverBlocked());
        if (watched.isEmpty()) {
            disarm();
            return;
        }
        // La alarma es real (RTC) aunque el reloj de limites esté sustituido en depuración: se
        // convierte la espera calculada en el reloj de limites a un instante del reloj del sistema.
        LimitClock clock = LimitClocks.current();
        long next = new LimitWarnPlanner(clock).nextAlarmMillis(watched);
        long wait = Math.max(1_000L, next - clock.nowMillis());
        scheduleIfSooner(System.currentTimeMillis() + wait);
    }

    /**
     * La alarma acaba de sonar: su trigger ya no está pendiente aunque el reloj del sistema haya
     * retrocedido unos segundos. Un trigger más lejano es de un arm() posterior y se queda.
     */
    public void onFired() {
        synchronized (LOCK) {
            if (prefs.getLong(KEY_NEXT_TRIGGER_AT, 0L)
                    <= System.currentTimeMillis() + LimitWarnPlanner.MIN_WAIT_MILLIS) {
                prefs.edit().remove(KEY_NEXT_TRIGGER_AT).apply();
            }
        }
    }

    /** Tras un tick: {@code nextMillis} es lo que devolvió UsageLimitChecker.run() (0 = no se sabe). */
    public void armAfterTick(long nextMillis) {
        if (nextMillis <= 0L) {
            arm();
            return;
        }
        long wait = Math.max(1_000L, nextMillis - LimitClocks.current().nowMillis());
        // Tampoco aquí se retrasa: una regla guardada mientras corría el tick ya armó antes.
        scheduleIfSooner(System.currentTimeMillis() + wait);
    }

    private void scheduleIfSooner(long triggerAt) {
        synchronized (LOCK) {
            long armed = prefs.getLong(KEY_NEXT_TRIGGER_AT, 0L);
            if (armed > System.currentTimeMillis() && armed <= triggerAt) return;
            scheduleAt(triggerAt);
        }
    }

    public void disarm() {
        synchronized (LOCK) {
            PendingIntent pi = buildPendingIntent(PendingIntent.FLAG_NO_CREATE);
            if (pi != null) {
                alarmManager.cancel(pi);
                pi.cancel();
            }
            prefs.edit().remove(KEY_NEXT_TRIGGER_AT).apply();
        }
    }

    private void scheduleAt(long triggerAt) {
        PendingIntent pi = buildPendingIntent(PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi);
        } catch (SecurityException e) {
            // Dispositivo denegó alarmas exactas — caer a inexacta para que el chequeo igual corra.
            logExactDenied(e);
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi);
        }
        prefs.edit().putLong(KEY_NEXT_TRIGGER_AT, triggerAt).apply();
    }

    /** De paquete: los tests JVM lo sustituyen (PackageManager no existe en la JVM). */
    Set<String> neverBlocked() {
        return ExemptPackages.resolveNeverBlocked(appContext);
    }

    /** De paquete, como el de abajo: android.util.Log tampoco existe en la JVM. */
    void logExactDenied(SecurityException e) {
        Log.w(TAG, "Exact alarm denied, falling back to inexact", e);
    }

    /** De paquete: los tests JVM lo sustituyen (PendingIntent e Intent no existen en la JVM). */
    PendingIntent buildPendingIntent(int extraFlags) {
        Intent intent = new Intent(appContext, UsageLimitReceiver.class);
        int flags = PendingIntent.FLAG_IMMUTABLE | extraFlags;
        return PendingIntent.getBroadcast(appContext, REQUEST_CODE, intent, flags);
    }
}
