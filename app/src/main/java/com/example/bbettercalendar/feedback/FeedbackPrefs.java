package com.example.bbettercalendar.feedback;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

/**
 * Interruptor de los efectos de sonido de la interfaz. Vive en SharedPreferences por lo mismo que
 * NotificationPrefs: es un flag suelto y una columna en Configuration subiría la versión de Room.
 */
public final class FeedbackPrefs {

    private static final String FILE = "bb_feedback_prefs";
    private static final String KEY_SOUND_EFFECTS = "sound_effects";

    private final SharedPreferences prefs;

    private FeedbackPrefs(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public static FeedbackPrefs from(@NonNull Context context) {
        return new FeedbackPrefs(context.getApplicationContext()
                .getSharedPreferences(FILE, Context.MODE_PRIVATE));
    }

    public boolean isSoundEffectsEnabled() {
        return prefs.getBoolean(KEY_SOUND_EFFECTS, true);
    }

    public void setSoundEffectsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SOUND_EFFECTS, enabled).apply();
    }
}
