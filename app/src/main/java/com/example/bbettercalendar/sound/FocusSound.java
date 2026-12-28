package com.example.bbettercalendar.sound;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RawRes;
import androidx.annotation.StringRes;

import com.example.bbettercalendar.R;

/**
 * Sonidos de fondo de Focus, en el orden del desplegable. Cada archivo es un fragmento corto que
 * {@link SoundSplicer} encadena sin fin; se generan con .claude/scripts/gen_focus_sounds.py (origen y
 * licencia de cada uno en res/raw/readme.txt).
 */
public enum FocusSound {
    AMBIENT("ambient", R.string.focus_sound_ambient, 0, R.raw.focus_sound_ambient, 24, 9),
    CHOIR("choir", R.string.focus_sound_choir, 0, R.raw.focus_sound_choir, 24, 9),
    GLIMMER("glimmer", R.string.focus_sound_glimmer, 0, R.raw.focus_sound_glimmer, 24, 9),
    DRIFT("drift", R.string.focus_sound_drift, 0, R.raw.focus_sound_drift, 24, 9),
    AIR("air", R.string.focus_sound_air, 0, R.raw.focus_sound_air, 24, 9),
    BELLS("bells", R.string.focus_sound_bells, 0, R.raw.focus_sound_bells, 24, 9),
    ALPHA("alpha", R.string.focus_sound_alpha, R.string.focus_sound_alpha_hint,
            R.raw.focus_sound_alpha, 24, 9),
    RAIN("rain", R.string.focus_sound_rain, 0, R.raw.focus_sound_rain, 6, 2),
    STREAM("stream", R.string.focus_sound_stream, 0, R.raw.focus_sound_stream, 6, 2);

    /** Lo que se guarda en preferencias: no cambiarlo. */
    @NonNull public final String key;
    @StringRes public final int nameRes;
    /** 0 = sin segunda línea. */
    @StringRes public final int hintRes;
    @RawRes final int rawRes;
    final int pieceSeconds;
    final int fadeSeconds;

    FocusSound(@NonNull String key, @StringRes int nameRes, @StringRes int hintRes, @RawRes int rawRes,
               int pieceSeconds, int fadeSeconds) {
        this.key = key;
        this.nameRes = nameRes;
        this.hintRes = hintRes;
        this.rawRes = rawRes;
        this.pieceSeconds = pieceSeconds;
        this.fadeSeconds = fadeSeconds;
    }

    /** Una clave desconocida (o ninguna) es el primero. */
    @NonNull
    public static FocusSound fromKey(@Nullable String key) {
        for (FocusSound sound : values()) {
            if (sound.key.equals(key)) {
                return sound;
            }
        }
        return AMBIENT;
    }
}
