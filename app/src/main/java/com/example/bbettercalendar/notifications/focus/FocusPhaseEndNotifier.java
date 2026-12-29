package com.example.bbettercalendar.notifications.focus;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.text.format.DateFormat;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.example.bbettercalendar.MainActivity;
import com.example.bbettercalendar.R;
import com.example.bbettercalendar.notifications.BBetterNotifier;
import com.example.bbettercalendar.notifications.NotificationChannels;
import com.example.bbettercalendar.notifications.NotificationIds;
import com.example.bbettercalendar.notifications.NotificationPrefs;
import com.example.bbettercalendar.notifications.NotificationSpec;

import java.util.Date;

/**
 * Aviso «fin de fase» del pomodoro (B.1): {@code bb_focus_alerts}, id {@link NotificationIds#FOCUS_PHASE_END}
 * (uno solo: el de la fase siguiente sustituye al anterior). Sólo se publica en segundo plano (quien
 * llama lo comprueba: en primer plano ya avisa la propia app) y si el usuario no lo apagó
 * ({@link NotificationPrefs#isFocusPhaseEndEnabled()}). Tocarlo abre la pantalla Focus.
 *
 * <p>Se retira al volver la app a primer plano ({@link #cancel}): nunca se queda colgado y desfasado.
 */
public final class FocusPhaseEndNotifier {

    private FocusPhaseEndNotifier() {}

    /** Publica el aviso del plan que acaba de terminar; no hace nada con {@link FocusPhaseAlarm.Plan#NONE}. */
    public static void post(@NonNull Context context, @NonNull FocusPhaseAlarm.Plan ended) {
        if (ended.notice != null) {
            post(context, ended.notice, ended.nextMinutes, ended.round, ended.rounds, 0L, false);
        }
    }

    public static void post(@NonNull Context context, @NonNull FocusPhaseAlarm.Notice notice, int nextMinutes) {
        post(context, notice, nextMinutes, 0, 0, 0L, false);
    }

    /**
     * @param round      ronda de la que habla el aviso (modo ciclos); 0 si de ninguna
     * @param rounds     rondas del ciclo; 0 sin límite
     * @param atWall     BREAK_ENDING: cuándo empieza la ronda; ROUND_COME_BACK / ROUND_LAST_CALL: hasta
     *                   cuándo se puede volver (cuenta atrás en el aviso). 0 en los demás
     * @param silent     sustituye al que ya está sin volver a sonar
     */
    static void post(@NonNull Context context, @NonNull FocusPhaseAlarm.Notice notice, int nextMinutes,
                     int round, int rounds, long atWall, boolean silent) {
        Context app = context.getApplicationContext();
        if (!NotificationPrefs.from(app).isFocusPhaseEndEnabled()) {
            return;
        }
        String title;
        String body;
        String channel = NotificationChannels.CHANNEL_FOCUS_ALERTS;
        switch (notice) {
            case FOCUS_DONE:
                title = app.getString(R.string.notif_focus_phase_focus_done_title);
                body = app.getString(R.string.notif_focus_phase_focus_done_body,
                        Math.max(1, nextMinutes));
                break;
            case BREAK_OVER:
                title = app.getString(R.string.notif_focus_phase_break_over_title);
                body = app.getString(R.string.notif_focus_phase_break_over_body);
                break;
            case ROUND_STARTED:
                // La ronda ya corre sin que el usuario lo sepa: aviso fuerte (canal propio).
                title = app.getString(R.string.notif_focus_phase_round_started_title);
                body = app.getString(R.string.notif_focus_phase_round_started_body,
                        Math.max(1, nextMinutes));
                channel = NotificationChannels.CHANNEL_FOCUS_ROUND_START;
                break;
            case BREAK_ENDING:
                title = app.getString(R.string.notif_focus_break_ending_title);
                body = app.getString(R.string.notif_focus_break_ending_body, roundLabel(app, round, rounds),
                        DateFormat.getTimeFormat(app).format(new Date(atWall)));
                break;
            case ROUND_COME_BACK:
                title = app.getString(R.string.notif_focus_round_come_back_title, round);
                body = app.getString(R.string.notif_focus_round_come_back_body);
                channel = NotificationChannels.CHANNEL_FOCUS_ROUND_START;
                break;
            case ROUND_LAST_CALL:
                title = app.getString(R.string.notif_focus_round_last_call_title);
                body = app.getString(R.string.notif_focus_round_last_call_body, round);
                channel = NotificationChannels.CHANNEL_FOCUS_ROUND_START;
                break;
            case ROUND_WAITING_APP_CLOSED:
                title = app.getString(R.string.notif_focus_phase_break_over_title);
                body = app.getString(R.string.notif_focus_round_waiting_body, roundLabel(app, round, rounds));
                channel = NotificationChannels.CHANNEL_FOCUS_ROUND_START;
                break;
            case PAUSE_ENDING:
                title = app.getString(R.string.notif_focus_pause_ending_title);
                body = app.getString(R.string.notif_focus_pause_ending_body);
                break;
            case PAUSE_OVER:
                // Como ROUND_STARTED: el tiempo ya corre sin que el usuario mire la app.
                title = app.getString(R.string.notif_focus_pause_over_title);
                body = app.getString(R.string.notif_focus_pause_over_body);
                channel = NotificationChannels.CHANNEL_FOCUS_ROUND_START;
                break;
            case PAUSE_OVER_APP_CLOSED:
                title = app.getString(R.string.notif_focus_pause_over_closed_title);
                body = app.getString(R.string.notif_focus_pause_over_closed_body);
                channel = NotificationChannels.CHANNEL_FOCUS_ROUND_START;
                break;
            case SESSION_COMPLETE:
            default:
                title = app.getString(R.string.notif_focus_phase_session_complete_title);
                body = app.getString(R.string.notif_focus_phase_session_complete_body);
                break;
        }
        NotificationSpec.Builder spec = new NotificationSpec.Builder(
                channel, NotificationIds.FOCUS_PHASE_END)
                .title(title)
                .body(body)
                .contentIntent(openFocus(app, NotificationIds.FOCUS_PHASE_END))
                .silent(silent)
                .autoCancel(true);
        if (notice == FocusPhaseAlarm.Notice.ROUND_COME_BACK
                || notice == FocusPhaseAlarm.Notice.ROUND_LAST_CALL) {
            // Pasada la hora ya no se puede volver: lo dice el aviso de fallo.
            spec.countdownTo(atWall)
                    .timeoutAfter(Math.max(1L, atWall - System.currentTimeMillis()))
                    .addAction(new NotificationCompat.Action(0, app.getString(R.string.notif_focus_round_action_back),
                            openFocus(app, NotificationIds.FOCUS_PHASE_END)))
                    .addAction(new NotificationCompat.Action(0, app.getString(R.string.notif_focus_round_action_end),
                            FocusPhaseEndReceiver.endCycleIntent(app)));
        }
        if (channel.equals(NotificationChannels.CHANNEL_FOCUS_ROUND_START)) {
            spec.vibrate(NotificationChannels.ROUND_START_VIBRATION)
                    .category(NotificationCompat.CATEGORY_ALARM);
        }
        new BBetterNotifier(app).notify(spec.build());
    }

    /** «3 de 4», o «3» sin límite de rondas. */
    @NonNull
    static String roundLabel(@NonNull Context app, int round, int rounds) {
        return rounds > 0 ? app.getString(R.string.notif_focus_round_of, round, rounds) : String.valueOf(round);
    }

    /** Avisos de un ciclo sobre la ronda de {@code round}: ver los parámetros de la versión privada. */
    public static void postRound(@NonNull Context context, @NonNull FocusPhaseAlarm.Notice notice,
                                 @NonNull FocusPhaseAlarm.Plan round, long atWall) {
        post(context, notice, round.nextMinutes, round.round, round.rounds, atWall, false);
    }

    /** El móvil se ha bloqueado: el minuto para volver espera, así que el aviso deja de contar. */
    public static void holdRound(@NonNull Context context, @NonNull FocusPhaseAlarm.Plan round) {
        post(context, FocusPhaseAlarm.Notice.ROUND_STARTED, round.nextMinutes, round.round, round.rounds, 0L, true);
    }

    /** Retira el aviso de fin de fase (la app volvió a primer plano). */
    public static void cancel(@NonNull Context context) {
        new BBetterNotifier(context.getApplicationContext()).cancel(NotificationIds.FOCUS_PHASE_END);
    }

    /**
     * Abre MainActivity y navega a Focus ({@link MainActivity#EXTRA_OPEN_FOCUS}, que la Activity
     * consume una vez). {@code requestCode} distingue los PendingIntent de cada notificación.
     *
     * <p>SINGLE_TOP además de CLEAR_TOP: MainActivity es {@code standard}, y CLEAR_TOP sin SINGLE_TOP
     * la destruye y la recrea, lo que limpiaría el {@code FocusSessionViewModel} (ámbito de la
     * Activity) y con él la sesión en marcha. Así la instancia viva recibe {@code onNewIntent}.
     */
    @NonNull
    static PendingIntent openFocus(@NonNull Context app, int requestCode) {
        Intent intent = new Intent(app, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_FOCUS, true);
        return PendingIntent.getActivity(app, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
