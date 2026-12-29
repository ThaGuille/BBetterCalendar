package com.example.bbettercalendar.notifications.focus;

import android.content.Context;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.notifications.BBetterNotifier;
import com.example.bbettercalendar.notifications.NotificationChannels;
import com.example.bbettercalendar.notifications.NotificationIds;
import com.example.bbettercalendar.notifications.NotificationSpec;

import dagger.hilt.android.qualifiers.ApplicationContext;

import javax.inject.Inject;
import javax.inject.Singleton;

@Singleton
public class FocusFailNotifier {

    private final Context appContext;
    private final BBetterNotifier notifier;

    @Inject
    public FocusFailNotifier(@ApplicationContext Context appContext, BBetterNotifier notifier) {
        this.appContext = appContext;
        this.notifier = notifier;
    }

    public void fire() {
        NotificationSpec spec = new NotificationSpec.Builder(
                NotificationChannels.CHANNEL_FOCUS_ALERTS,
                NotificationIds.FOCUS_FAIL)
                .title(appContext.getString(R.string.notif_focus_fail_title))
                .body(appContext.getString(R.string.notif_focus_fail_body))
                .openMainActivity(appContext)
                .build();

        notifier.notify(spec);
    }

    /** Modo ciclos: falló la ronda {@code round}; las anteriores cuentan y esta se puede repetir. */
    public void fireRound(int round) {
        notifier.notify(new NotificationSpec.Builder(
                NotificationChannels.CHANNEL_FOCUS_ALERTS,
                NotificationIds.FOCUS_FAIL)
                .title(appContext.getString(R.string.focus_round_failed_title, round))
                .body(roundFailedBody(appContext, round))
                .contentIntent(FocusPhaseEndNotifier.openFocus(appContext, NotificationIds.FOCUS_FAIL))
                .build());
    }

    /** Lo mismo en el aviso y en el diálogo al volver. */
    public static String roundFailedBody(Context context, int round) {
        int before = round - 1;
        return before <= 0 ? context.getString(R.string.focus_round_failed_body_first)
                : context.getResources().getQuantityString(R.plurals.focus_round_failed_body, before, before);
    }
}
