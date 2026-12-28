package com.example.bbettercalendar.notifications.usage;

import android.content.Context;
import android.text.format.DateFormat;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.notifications.BBetterNotifier;
import com.example.bbettercalendar.notifications.NotificationChannels;
import com.example.bbettercalendar.notifications.NotificationSpec;

import dagger.hilt.android.qualifiers.ApplicationContext;

import java.util.Date;

import javax.inject.Inject;
import javax.inject.Singleton;

// Las dos notificaciones (warn-only, nunca bloquean): aviso previo y límite agotado, por límite y
// tramo, también para la regla del móvil. IDs por ámbito y periodo para que cada límite tenga su propia notificación (no se pisan entre sí ni con las
// de eventos [100_000+] o focus [50_001]).
@Singleton
public class UsageLimitNotifier {

    private static final int WARN_ID_BASE = 60_000;
    private static final int REACHED_ID_BASE = 61_000;
    private static final String PHONE_TARGET = "@phone";

    private final Context appContext;
    private final BBetterNotifier notifier;

    @Inject
    public UsageLimitNotifier(@ApplicationContext Context appContext, BBetterNotifier notifier) {
        this.appContext = appContext;
        this.notifier = notifier;
    }

    /** Aviso "antes": faltan pocos minutos en el tramo. target puede ser un paquete o "@phone". */
    public void warn(String target, String label, int minutesLeft, int periodHours,
                     long expiresInMillis) {
        boolean phone = isPhone(target);
        String title = phone
                ? appContext.getString(R.string.notif_limit_warn_title_phone)
                : appContext.getString(R.string.notif_limit_warn_title_app, label);
        // Sin "hoy" en tramos cortos: solo el limite de 24 h habla del dia.
        int plural = periodHours >= 24
                ? R.plurals.notif_limit_warn_body_day : R.plurals.notif_limit_warn_body_tramo;
        NotificationSpec spec = new NotificationSpec.Builder(
                NotificationChannels.CHANNEL_USAGE_LIMITS,
                WARN_ID_BASE + idFor(target, periodHours))
                .title(title)
                .body(appContext.getResources().getQuantityString(plural, minutesLeft, minutesLeft))
                .timeoutAfter(expiresInMillis)
                .openMainActivity(appContext)
                .build();

        notifier.notify(spec);
    }

    /** Aviso "agotado": vuelve a releaseAtMillis (o manana si el tramo acaba a medianoche). */
    public void reached(String target, String label, int periodHours, long releaseAtMillis,
                        boolean returnsTomorrow, long expiresInMillis) {
        cancelWarn(target, periodHours); // «quedan 5 min» ya no es verdad
        boolean phone = isPhone(target);
        String title = phone
                ? appContext.getString(R.string.notif_limit_reached_title_phone)
                : appContext.getString(R.string.notif_limit_reached_title_app, label);
        String body;
        if (returnsTomorrow) {
            body = appContext.getString(R.string.notif_limit_reached_body_day);
        } else {
            String time = DateFormat.getTimeFormat(appContext).format(new Date(releaseAtMillis));
            body = appContext.getString(R.string.notif_limit_reached_body_tramo, time);
        }
        NotificationSpec spec = new NotificationSpec.Builder(
                NotificationChannels.CHANNEL_USAGE_LIMITS,
                REACHED_ID_BASE + idFor(target, periodHours))
                .title(title)
                .body(body)
                .timeoutAfter(expiresInMillis)
                .openMainActivity(appContext)
                .build();

        notifier.notify(spec);
    }

    public void cancelWarn(String target, int periodHours) {
        notifier.cancel(WARN_ID_BASE + idFor(target, periodHours));
    }

    public void cancelReached(String target, int periodHours) {
        notifier.cancel(REACHED_ID_BASE + idFor(target, periodHours));
    }

    private static boolean isPhone(String target) {
        return PHONE_TARGET.equals(target);
    }

    // Un id por ambito y periodo: los dos limites de una regla no se pisan entre si.
    private static int idFor(String target, int periodHours) {
        return Math.abs((target + "|" + periodHours).hashCode() % 1000);
    }
}
