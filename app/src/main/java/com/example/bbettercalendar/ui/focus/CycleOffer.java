package com.example.bbettercalendar.ui.focus;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

/**
 * Cuándo se propone el modo ciclos: al acabar el segundo pomodoro (o siguientes) de una racha seguida. Dos
 * van seguidos si entre el final de uno y el principio del otro pasa como mucho {@link #maxGap}. «Ahora no»
 * lo calla hasta el día siguiente, y a la tercera negativa no vuelve.
 *
 * <p>Se guarda en SharedPreferences para que la racha siga si Android mata la app entre dos pomodoros.
 */
public final class CycleOffer {

    static final int MIN_IN_A_ROW = 2;
    static final int MAX_REFUSALS = 3;
    /** Margen sobre el descanso configurado: levantarse, volver y darle al play. */
    static final long AFTER_REST_MILLIS = 5 * 60_000L;

    private static final String FILE = "bb_cycle_offer";
    private static final String KEY_COUNT = "in_a_row";
    private static final String KEY_FOCUSED = "focused_millis";
    private static final String KEY_LAST_LENGTH = "last_length";
    private static final String KEY_LAST_END = "last_end_wall";
    private static final String KEY_MUTED_DAY = "muted_day";
    private static final String KEY_REFUSALS = "refusals";

    private final SharedPreferences prefs;

    public static CycleOffer from(@NonNull Context context) {
        return new CycleOffer(context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE));
    }

    CycleOffer(@NonNull SharedPreferences prefs) {
        this.prefs = prefs;
    }

    /** Hueco máximo entre dos pomodoros seguidos: medio pomodoro, o el descanso y cinco minutos más. */
    static long maxGap(long focusMillis, long restMillis) {
        return Math.max(focusMillis / 2, restMillis + AFTER_REST_MILLIS);
    }

    /** Empieza un pomodoro: si llega tarde, la racha vuelve a cero. */
    public void onFocusStarted(long nowWall, long restMillis) {
        long gap = nowWall - prefs.getLong(KEY_LAST_END, 0L);
        // Un hueco negativo es un reloj cambiado hacia atrás: no se puede medir.
        if (gap < 0 || gap > maxGap(prefs.getLong(KEY_LAST_LENGTH, 0L), restMillis)) {
            reset();
        }
    }

    public void onFocusCompleted(long nowWall, long lengthMillis) {
        prefs.edit().putInt(KEY_COUNT, inARow() + 1)
                .putLong(KEY_FOCUSED, focusedMillis() + lengthMillis)
                .putLong(KEY_LAST_LENGTH, lengthMillis)
                .putLong(KEY_LAST_END, nowWall).apply();
    }

    /** Un pomodoro fallado corta la racha. */
    public void reset() {
        prefs.edit().remove(KEY_COUNT).remove(KEY_FOCUSED).apply();
    }

    public int inARow() {
        return prefs.getInt(KEY_COUNT, 0);
    }

    /** Lo concentrado en la racha. */
    public long focusedMillis() {
        return prefs.getLong(KEY_FOCUSED, 0L);
    }

    /** @param today día de hoy en ISO */
    public boolean shouldOffer(@NonNull String today) {
        return inARow() >= MIN_IN_A_ROW && prefs.getInt(KEY_REFUSALS, 0) < MAX_REFUSALS
                && !today.equals(prefs.getString(KEY_MUTED_DAY, null));
    }

    /** @param refused pulsó «Ahora no»; false si solo cerró la hoja, que no cuenta como negativa. */
    public void mute(@NonNull String today, boolean refused) {
        SharedPreferences.Editor e = prefs.edit().putString(KEY_MUTED_DAY, today);
        if (refused) {
            e.putInt(KEY_REFUSALS, prefs.getInt(KEY_REFUSALS, 0) + 1);
        }
        e.apply();
    }
}
