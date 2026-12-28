package com.example.bbettercalendar.blocking;

import android.content.Context;
import android.content.SharedPreferences;

// Interruptor "modo bloqueo total" del pomodoro: mientras está activo, BlockDecisionEngine cubre
// CUALQUIER app que no sea la nuestra ni el launcher (ver focusExemptPackages), no sólo las que
// tienen un AppRule con límite. Vive en SharedPreferences, igual que BlockingSettings (no es
// por-app, no justifica columna nueva, regla #6). El escritor durante operación normal es
// FocusSessionViewModel (ui/focus, u2): lo recalcula en cada transición, así que queda activo exactamente
// mientras hay un ciclo de
// concentración corriendo (TIMER_RUNNING) Y el usuario lo armó con el botón 🚫.
//
// Riesgo de "kill-trap": si el proceso muere con esto en true, no queda ningún timer vivo que lo
// vuelva a poner en false -> bloquearía el teléfono entero indefinidamente. Por eso
// BlockerAccessibilityService.onServiceConnected() lo limpia SIEMPRE al (re)conectar: el servicio
// comparte proceso con la app (sin android:process), así que un kill se lleva por delante también
// al servicio, y el reconecto que el sistema fuerza es el punto de auto-sanación.
public final class FocusBlockState {

    private static final String PREFS_NAME = "focus_block_state";
    private static final String KEY_ACTIVE = "focus_block_active";
    private static final String KEY_ENDS_AT = "focus_block_ends_at";
    private static final String KEY_PAUSE_SPENT = "focus_block_pause_spent";
    // El fin se recalcula en cada transición (reloj de pared + lo que queda) y baila unos ms: por
    // debajo de esto es el mismo y no se avisa a nadie.
    private static final long SAME_END_MILLIS = 1_000L;

    private FocusBlockState() { }

    public static boolean isActive(Context context) {
        return prefs(context).getBoolean(KEY_ACTIVE, false);
    }

    public static void setActive(Context context, boolean active) {
        set(prefs(context), active, 0L, false);
    }

    /** Bloqueo en marcha: cuándo acaba la concentración (reloj de pared) y si ya gastó su pausa. */
    public static void setBlocking(Context context, long endsAtMillis, boolean pauseSpent) {
        set(prefs(context), true, endsAtMillis, pauseSpent);
    }

    /** Fin de la concentración que bloquea; 0 si no se sabe. */
    public static long endsAtMillis(Context context) {
        return prefs(context).getLong(KEY_ENDS_AT, 0L);
    }

    /** La concentración que bloquea ya usó su única pausa. */
    public static boolean isPauseSpent(Context context) {
        return prefs(context).getBoolean(KEY_PAUSE_SPENT, false);
    }

    static void set(SharedPreferences prefs, boolean active, long endsAtMillis, boolean pauseSpent) {
        if (prefs.getBoolean(KEY_ACTIVE, false) == active
                && prefs.getBoolean(KEY_PAUSE_SPENT, false) == pauseSpent
                && Math.abs(prefs.getLong(KEY_ENDS_AT, 0L) - endsAtMillis) < SAME_END_MILLIS) return;
        prefs.edit().putBoolean(KEY_ACTIVE, active).putLong(KEY_ENDS_AT, endsAtMillis)
                .putBoolean(KEY_PAUSE_SPENT, pauseSpent).apply();
    }

    /**
     * Avisa (hilo principal) cada vez que el bloqueo empieza, acaba o cambia de hora de fin; puede
     * llamar varias veces por cambio. Hay que guardar la Subscription: SharedPreferences retiene sus
     * listeners con referencias débiles.
     */
    public static FocusAllowlist.Subscription observe(Context context, Runnable onChanged) {
        return observe(prefs(context), onChanged);
    }

    static FocusAllowlist.Subscription observe(SharedPreferences prefs, Runnable onChanged) {
        final SharedPreferences.OnSharedPreferenceChangeListener inner = (p, key) -> onChanged.run();
        prefs.registerOnSharedPreferenceChangeListener(inner);
        return () -> prefs.unregisterOnSharedPreferenceChangeListener(inner);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
