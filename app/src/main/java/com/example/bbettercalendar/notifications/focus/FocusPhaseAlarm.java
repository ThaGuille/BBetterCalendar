package com.example.bbettercalendar.notifications.focus;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ProcessLifecycleOwner;

import com.example.bbettercalendar.notifications.NotificationIds;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.Settings;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.State;

/**
 * Alarma exacta al final de la fase en curso del pomodoro (plan sistema-notificaciones, B.1).
 *
 * <p>El contador del {@code FocusSessionViewModel} vive en un Handler del hilo principal, que con la
 * pantalla apagada / Doze se retrasa (uptimeMillis no avanza dormido). Mientras una fase CORRE se
 * mantiene UNA alarma {@code RTC_WAKEUP} exacta (request code {@link NotificationIds#REQ_FOCUS_PHASE_END})
 * a su fin de reloj; cualquier otro estado la cancela. El único escritor es la sincronización por
 * transición del ViewModel (como {@code syncBlockState} / {@code syncForegroundService}), nunca el tick.
 *
 * <p>Al sonar, {@link FocusPhaseEndReceiver}: si hay una sesión viva en este proceso ({@link #liveSession()})
 * le pide que avance (la transición, el aviso y la alarma siguiente salen de ahí, sin duplicados);
 * si no (el proceso había muerto), publica el aviso con los extras de la alarma.
 *
 * <p>La decisión «qué programar para este estado» es {@link #plan} (Java puro, JUnit).
 */
public final class FocusPhaseAlarm {

    private static final String TAG = "FocusPhaseAlarm";

    static final String EXTRA_NOTICE = "bb_focus_phase_notice";
    static final String EXTRA_NEXT_MINUTES = "bb_focus_phase_next_minutes";
    static final String EXTRA_ROUND = "bb_focus_phase_round";
    static final String EXTRA_ROUNDS = "bb_focus_phase_rounds";

    private static final long MINUTE_MILLIS = 60_000L;
    /** Modo ciclos: cuánto antes del final del descanso sale el aviso suave. */
    public static final long BREAK_WARNING_MILLIS = MINUTE_MILLIS;

    /** Qué aviso toca cuando acaba la fase que corre. */
    public enum Notice {
        /** Acaba una concentración y empieza un descanso ({@link Plan#nextMinutes} = su duración). */
        FOCUS_DONE,
        /** Acaba un descanso sin auto-ciclo: el temporizador espera a que el usuario empiece. */
        BREAK_OVER,
        /**
         * Acaba un descanso con auto-ciclo y la siguiente concentración YA ha arrancado sola
         * ({@link Plan#nextMinutes} = su duración). Aviso fuerte: canal propio con vibración y sonido.
         */
        ROUND_STARTED,
        /** Lo mismo con el proceso muerto: la ronda no corre hasta abrir BBetter. */
        ROUND_WAITING_APP_CLOSED,
        /** Modo ciclos: al descanso le queda un minuto y la ronda siguiente empezará sola. */
        BREAK_ENDING,
        /** La ronda empezó sola y el usuario está en otra app: tiene un minuto para volver. */
        ROUND_COME_BACK,
        /** Último aviso de ese minuto. */
        ROUND_LAST_CALL,
        /** Último ciclo o descanso desactivado: se acabó la sesión. */
        SESSION_COMPLETE,
        /** A la pausa del modo bloqueo le queda poco (lo publica el tick, no la alarma). */
        PAUSE_ENDING,
        /** Acabó la pausa del modo bloqueo: la concentración sigue y las apps se bloquean. */
        PAUSE_OVER,
        /** Lo mismo con el proceso muerto: nada corre ni se bloquea hasta abrir BBetter. */
        PAUSE_OVER_APP_CLOSED
    }

    /** Lo que hay que programar: nada ({@link #NONE}) o una alarma en {@link #triggerAtWallMillis}. */
    public static final class Plan {
        public static final Plan NONE = new Plan(0L, null, 0);

        public final long triggerAtWallMillis;
        @Nullable public final Notice notice;
        public final int nextMinutes;
        /** Ronda que empieza, en los avisos que hablan de una; 0 en los demás. */
        public final int round;
        /** Rondas del ciclo; 0 sin límite (o sin ronda). */
        public final int rounds;

        Plan(long triggerAtWallMillis, @Nullable Notice notice, int nextMinutes) {
            this(triggerAtWallMillis, notice, nextMinutes, 0, 0);
        }

        Plan(long triggerAtWallMillis, @Nullable Notice notice, int nextMinutes, int round, int rounds) {
            this.triggerAtWallMillis = triggerAtWallMillis;
            this.notice = notice;
            this.nextMinutes = nextMinutes;
            this.round = round;
            this.rounds = rounds;
        }

        /** El mismo plan para la ronda {@code round} de {@code rounds} (los bloques de una tarea). */
        @NonNull
        public Plan withRound(int round, int rounds) {
            return notice == Notice.ROUND_STARTED
                    ? new Plan(triggerAtWallMillis, notice, nextMinutes, round, rounds) : this;
        }

        public boolean isNone() {
            return notice == null;
        }
    }

    /** La sesión del proceso (el ViewModel), para que el receiver la haga avanzar. Hilo principal. */
    public interface LiveSession {
        void onPhaseAlarm();

        /** Un minuto antes del final del descanso (modo ciclos). */
        void onBreakEndingAlarm();

        /** «Terminar el ciclo», desde el aviso de la ronda que ha empezado sola. */
        void onEndCycleRequested();
    }

    @Nullable private static LiveSession liveSession;

    private FocusPhaseAlarm() {}

    // ================================================================ decisión pura

    /**
     * Qué programar para este estado. Replica las reglas de {@code FocusTimerStateMachine}
     * ({@code completeFocus} / {@code completeRest}) para saber qué viene después.
     *
     * @param remainingMillis lo que le queda a la cuenta atrás en curso
     * @param nowWallMillis   reloj de pared (System.currentTimeMillis)
     * @param cyclesCompleted ciclos cerrados hasta ahora (se incrementa al acabar un descanso)
     */
    @NonNull
    public static Plan plan(@NonNull State state, long remainingMillis, long nowWallMillis,
                            @NonNull Settings settings, int cyclesCompleted) {
        long endsAt = nowWallMillis + Math.max(0L, remainingMillis);
        if (state == State.RUNNING) {
            boolean restFollows = settings.restEnabled && (!settings.autoCycle
                    || cyclesCompleted < settings.cycles || settings.infiniteCycles);
            return restFollows
                    ? new Plan(endsAt, Notice.FOCUS_DONE, minutesOf(settings.restMillis))
                    : new Plan(endsAt, Notice.SESSION_COMPLETE, 0);
        }
        if (state == State.RUNNING_REST) {
            if (!settings.autoCycle) {
                return new Plan(endsAt, Notice.BREAK_OVER, 0);
            }
            boolean lastRound = !settings.infiniteCycles && cyclesCompleted + 1 >= settings.cycles;
            return lastRound
                    ? new Plan(endsAt, Notice.SESSION_COMPLETE, 0)
                    : new Plan(endsAt, Notice.ROUND_STARTED, minutesOf(settings.focusMillis),
                            cyclesCompleted + 2, settings.infiniteCycles ? 0 : settings.cycles);
        }
        return Plan.NONE;
    }

    /**
     * El aviso suave de antes de {@code ending}: solo si acaba un descanso tras el que la ronda empieza
     * sola, y si aún falta más de {@link #BREAK_WARNING_MILLIS}.
     */
    @NonNull
    public static Plan breakEndingPlan(@NonNull Plan ending, long nowWallMillis) {
        long at = ending.triggerAtWallMillis - BREAK_WARNING_MILLIS;
        return ending.notice == Notice.ROUND_STARTED && at > nowWallMillis
                ? new Plan(at, Notice.BREAK_ENDING, 0, ending.round, ending.rounds) : Plan.NONE;
    }

    /** Pausa limitada del modo bloqueo: al acabar, la concentración sigue sola. */
    @NonNull
    public static Plan pausePlan(long pauseRemainingMillis, long nowWallMillis) {
        return new Plan(nowWallMillis + Math.max(0L, pauseRemainingMillis), Notice.PAUSE_OVER, 0);
    }

    /** El aviso que toca cuando la alarma suena sin sesión viva (el proceso había muerto). */
    @NonNull
    static Notice noticeWithoutSession(@NonNull Notice scheduled) {
        return scheduled == Notice.PAUSE_OVER ? Notice.PAUSE_OVER_APP_CLOSED
                : scheduled == Notice.ROUND_STARTED ? Notice.ROUND_WAITING_APP_CLOSED : scheduled;
    }

    /** Minutos redondeados, al menos 1 (un descanso de 30 s no dice «0 min»). */
    static int minutesOf(long millis) {
        return (int) Math.max(1L, Math.round(millis / (double) MINUTE_MILLIS));
    }

    // ================================================================ sesión viva

    @MainThread
    public static void attach(@NonNull LiveSession session) {
        liveSession = session;
    }

    @MainThread
    public static void detach(@NonNull LiveSession session) {
        if (liveSession == session) {
            liveSession = null;
        }
    }

    @MainThread
    @Nullable
    static LiveSession liveSession() {
        return liveSession;
    }

    /**
     * La app está a la vista (alguna Activity en STARTED), a nivel de proceso. Si el proceso arrancó
     * por la alarma no hay ninguna: CREATED, no primer plano.
     */
    @MainThread
    public static boolean isAppInForeground() {
        return ProcessLifecycleOwner.get().getLifecycle().getCurrentState()
                .isAtLeast(Lifecycle.State.STARTED);
    }

    // ================================================================ AlarmManager

    /**
     * Programa (o sustituye) la alarma de {@code plan}, o la cancela si es {@link Plan#NONE}, y con ella la
     * del aviso suave del final del descanso.
     */
    public static void sync(@NonNull Context context, @NonNull Plan plan) {
        sync(context, plan, NotificationIds.REQ_FOCUS_PHASE_END);
        // Antes de Android 12 dos alarmas seguidas con el móvil dormido se separan minutos, y esta
        // retrasaría la que importa: ahí el aviso suave solo sale del tick, con el móvil en uso.
        sync(context, Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? breakEndingPlan(plan, System.currentTimeMillis()) : Plan.NONE,
                NotificationIds.REQ_FOCUS_BREAK_ENDING);
    }

    private static void sync(@NonNull Context context, @NonNull Plan plan, int requestCode) {
        Context app = context.getApplicationContext();
        AlarmManager alarms = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            return;
        }
        if (plan.isNone()) {
            PendingIntent existing = pendingIntent(app, null, requestCode, PendingIntent.FLAG_NO_CREATE);
            if (existing != null) {
                alarms.cancel(existing);
                existing.cancel();
            }
            return;
        }
        PendingIntent pi = pendingIntent(app, plan, requestCode, PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plan.triggerAtWallMillis, pi);
        } catch (SecurityException e) {
            // Sin permiso de alarmas exactas: inexacta, pero sigue saliendo (como AlarmReminderCore).
            Log.w(TAG, "Exact alarm denied, falling back to inexact", e);
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plan.triggerAtWallMillis, pi);
        }
    }

    /** Los extras no cuentan para la identidad del PendingIntent: cancelar no necesita el plan. */
    private static PendingIntent pendingIntent(Context app, @Nullable Plan plan, int requestCode,
                                               int extraFlags) {
        Intent intent = new Intent(app, FocusPhaseEndReceiver.class);
        if (plan != null && plan.notice != null) {
            intent.putExtra(EXTRA_NOTICE, plan.notice.name());
            intent.putExtra(EXTRA_NEXT_MINUTES, plan.nextMinutes);
            intent.putExtra(EXTRA_ROUND, plan.round);
            intent.putExtra(EXTRA_ROUNDS, plan.rounds);
        }
        return PendingIntent.getBroadcast(app, requestCode, intent,
                PendingIntent.FLAG_IMMUTABLE | extraFlags);
    }

    /** Lee el aviso de los extras de la alarma; null si faltan o no se reconocen. */
    @Nullable
    static Notice noticeFrom(@Nullable String name) {
        if (name == null) {
            return null;
        }
        try {
            return Notice.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
