package com.example.bbettercalendar.notifications.focus;

import com.example.bbettercalendar.ui.focus.FocusAwayLedger;
import com.example.bbettercalendar.notifications.BBetterNotifier;
import com.example.bbettercalendar.notifications.FocusRunningFlag;
import com.example.bbettercalendar.notifications.NotificationIds;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;

/**
 * Suena la alarma de fin de fase ({@link FocusPhaseAlarm}). Corre en el hilo principal.
 *
 * <ul>
 *   <li>Sesión viva en el proceso: se le pide que avance. La transición, el aviso (sólo en segundo
 *       plano) y la alarma de la fase siguiente salen de ahí, así que nunca hay dos avisos.</li>
 *   <li>Sin sesión viva (el proceso había muerto y la alarma lo ha arrancado): se publica el aviso
 *       con los extras de la alarma, si la app no está a la vista. La sesión se termina de cerrar al
 *       restaurarse (SavedStateHandle) cuando el usuario vuelva. Si había dejado la app a medias
 *       ({@link FocusAwayLedger}), el aviso es el de fallo.</li>
 * </ul>
 */
public class FocusPhaseEndReceiver extends BroadcastReceiver {

    private static final String ACTION_END_CYCLE = "com.example.bbettercalendar.FOCUS_END_CYCLE";

    /** «Terminar el ciclo», en los avisos de una ronda que ha empezado sola. */
    @NonNull
    static PendingIntent endCycleIntent(@NonNull Context app) {
        return PendingIntent.getBroadcast(app, NotificationIds.REQ_FOCUS_END_CYCLE,
                new Intent(app, FocusPhaseEndReceiver.class).setAction(ACTION_END_CYCLE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        FocusPhaseAlarm.LiveSession live = FocusPhaseAlarm.liveSession();
        if (intent != null && ACTION_END_CYCLE.equals(intent.getAction())) {
            FocusPhaseEndNotifier.cancel(context);
            if (live != null) {
                live.onEndCycleRequested();
            } else {
                FocusAwayLedger.from(context).endCycle();
                FocusPhaseAlarm.sync(context, FocusPhaseAlarm.Plan.NONE);
                FocusRunningFlag.clear(context); // los avisos diarios y de amigos ya no se callan
            }
            return;
        }
        boolean breakEnding = intent != null && FocusPhaseAlarm.Notice.BREAK_ENDING.name()
                .equals(intent.getStringExtra(FocusPhaseAlarm.EXTRA_NOTICE));
        if (live != null) {
            if (breakEnding) {
                live.onBreakEndingAlarm();
            } else {
                live.onPhaseAlarm();
            }
            return;
        }
        // Con el proceso muerto la ronda no empieza sola: ese aviso mentiría, y el del final ya dice que esperan.
        if (intent == null || breakEnding || FocusPhaseAlarm.isAppInForeground()) {
            return;
        }
        FocusPhaseAlarm.Notice notice =
                FocusPhaseAlarm.noticeFrom(intent.getStringExtra(FocusPhaseAlarm.EXTRA_NOTICE));
        if (notice == null) {
            return;
        }
        // El usuario se había ido y el proceso murió antes de contarlo: no se anuncia como completada.
        if (FocusAwayLedger.from(context).isAbandoned(System.currentTimeMillis())) {
            Context app = context.getApplicationContext();
            new FocusFailNotifier(app, new BBetterNotifier(app)).fire();
            return;
        }
        FocusPhaseEndNotifier.post(context, FocusPhaseAlarm.noticeWithoutSession(notice),
                intent.getIntExtra(FocusPhaseAlarm.EXTRA_NEXT_MINUTES, 0),
                intent.getIntExtra(FocusPhaseAlarm.EXTRA_ROUND, 0),
                intent.getIntExtra(FocusPhaseAlarm.EXTRA_ROUNDS, 0), 0L, false);
    }
}
