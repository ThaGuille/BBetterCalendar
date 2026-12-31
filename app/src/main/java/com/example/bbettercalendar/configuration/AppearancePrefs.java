package com.example.bbettercalendar.configuration;

import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;

/**
 * Aspecto de la app: de día, de noche o el del móvil (rediseño). Vive en SharedPreferences, como
 * {@code NotificationPrefs}: una columna nueva en {@code Configuration} pediría una migración de Room.
 *
 * <p>Desde Android 12 lo guarda también el sistema ({@link UiModeManager#setApplicationNightMode}), que así pinta
 * con el modo elegido la ventana de arranque, antes de que exista el proceso. En los anteriores lo aplica
 * AppCompat al adjuntar cada actividad. Un contexto que no sale de una actividad pasa por {@link #themed}.
 */
public final class AppearancePrefs {

    public enum Mode { AUTO, DAY, NIGHT }

    private static final String FILE = "bb_appearance_prefs";
    private static final String KEY_MODE = "mode";

    private AppearancePrefs() { }

    @NonNull
    public static Mode get(@NonNull Context context) {
        return parse(prefs(context).getString(KEY_MODE, null));
    }

    /** Un valor que esta versión no conoce vale como «Automático». */
    @NonNull
    static Mode parse(String saved) {
        for (Mode mode : Mode.values()) {
            if (mode.name().equals(saved)) return mode;
        }
        return Mode.AUTO;
    }

    /** Guarda y aplica: las actividades abiertas se recrean si el modo cambia. */
    public static void set(@NonNull Context context, @NonNull Mode mode) {
        prefs(context).edit().putString(KEY_MODE, mode.name()).apply();
        apply(context, mode);
    }

    /** Al crear el proceso, antes de que exista ninguna actividad. */
    public static void applyAtStart(@NonNull Context context) {
        apply(context, get(context));
    }

    private static void apply(Context context, Mode mode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            UiModeManager manager = context.getSystemService(UiModeManager.class);
            if (manager != null) {
                // AUTO deja la app sin modo propio: sigue al sistema. Repetir el mismo no hace nada.
                manager.setApplicationNightMode(mode == Mode.DAY ? UiModeManager.MODE_NIGHT_NO
                        : mode == Mode.NIGHT ? UiModeManager.MODE_NIGHT_YES : UiModeManager.MODE_NIGHT_AUTO);
                return;
            }
        }
        AppCompatDelegate.setDefaultNightMode(mode == Mode.DAY ? AppCompatDelegate.MODE_NIGHT_NO
                : mode == Mode.NIGHT ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    /** {@code base} con los recursos del modo elegido: para lo que se infla desde un servicio (la portada). */
    @NonNull
    public static Context themed(@NonNull Context base) {
        Mode mode = get(base);
        return mode == Mode.AUTO ? base : withNight(base, mode == Mode.NIGHT);
    }

    /** {@code base} con los recursos de noche o de día, elija lo que elija el usuario. */
    @NonNull
    public static Context withNight(@NonNull Context base, boolean night) {
        Configuration config = new Configuration(base.getResources().getConfiguration());
        setNight(config, night);
        return base.createConfigurationContext(config);
    }

    public static void setNight(@NonNull Configuration config, boolean night) {
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (night ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
