package com.example.bbettercalendar.notifications;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.bbettercalendar.configuration.Configuration;
import com.example.bbettercalendar.configuration.ConfigurationManager;

import java.util.concurrent.TimeUnit;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Cuándo se pide el permiso de avisos. Nunca al abrir la app: una pantalla llama a {@link #want} cuando
 * la persona hace algo que avisa, y {@code MainActivity} enseña {@code NotificationAskSheet}, que lo
 * explica antes del diálogo de Android. Como mucho {@link #MAX_ASKS} veces, con espera entre ellas.
 */
@Singleton
public class PermissionGate {

    static final long RETRY_AFTER_FIRST_DENY_MILLIS = TimeUnit.DAYS.toMillis(7);
    static final long RETRY_AFTER_SECOND_DENY_MILLIS = TimeUnit.DAYS.toMillis(14);
    static final int MAX_ASKS = 3;

    private final ConfigurationManager configurationManager;
    private final MutableLiveData<AskReason> wanted = new MutableLiveData<>();

    @Inject
    public PermissionGate(ConfigurationManager configurationManager) {
        this.configurationManager = configurationManager;
    }

    /** La persona acaba de pedir algo que avisa. Vale desde cualquier hilo; no enseña nada por sí solo. */
    public void want(@NonNull AskReason reason) {
        wanted.postValue(reason);
    }

    /** Motivo pendiente de enseñar, o null. */
    public LiveData<AskReason> getWanted() {
        return wanted;
    }

    /** Hilo principal: el motivo ya se ha enseñado, o no toca enseñarlo. */
    public void clearWanted() {
        wanted.setValue(null);
    }

    /** True si falta el permiso y toca ofrecerlo. */
    public boolean shouldOffer(Context context, @NonNull AskReason reason) {
        if (!PermissionHelper.requiresRuntimePostNotificationsPermission()) return false;
        if (PermissionHelper.notificationsGranted(context)) return false;
        return isTime(configurationManager.getConfiguration(), reason, System.currentTimeMillis());
    }

    static boolean isTime(@Nullable Configuration config, @NonNull AskReason reason, long nowMillis) {
        if (config == null) return false;
        int asked = config.getNotificationPermissionAskCount();
        long waited = nowMillis - config.getNotificationPermissionLastAskedMillis();
        if (asked >= MAX_ASKS) return false;
        if (asked == 0 || reason == AskReason.NEXT_SESSION) return true;
        return waited >= (asked == 1 ? RETRY_AFTER_FIRST_DENY_MILLIS : RETRY_AFTER_SECOND_DENY_MILLIS);
    }

    /** La hoja está en pantalla: cuenta como una vez, conteste lo que conteste. */
    public void recordOffer() {
        Configuration config = configurationManager.getConfiguration();
        if (config == null) return;
        config.setNotificationPermissionAskCount(config.getNotificationPermissionAskCount() + 1);
        config.setNotificationPermissionLastAskedMillis(System.currentTimeMillis());
        configurationManager.updateConfiguration(config);
    }
}
