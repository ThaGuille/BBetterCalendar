package com.example.bbettercalendar.ui.focus;

import androidx.annotation.NonNull;

/**
 * Lo que enseña el círculo pequeño del modo ciclos ({@link CycleMoonView}): un tramo por ronda, que se
 * rellena mientras se concentra y se queda lleno en el descanso. Sin límite de rondas va de cuatro en
 * cuatro. Java puro, probado en la JVM.
 */
final class CycleProgress {

    /** Tramos del círculo cuando el ciclo no tiene número de rondas. */
    static final int ENDLESS_BLOCK = 4;

    final int segments;
    /** Tramos llenos. */
    final int done;
    /** Parte llena del tramo siguiente, 0..1. */
    final float fraction;
    /** Ronda en curso, la primera es la 1. */
    final int round;
    /** 0 sin límite. */
    final int total;

    private CycleProgress(int segments, int done, float fraction, int round, int total) {
        this.segments = segments;
        this.done = done;
        this.fraction = fraction;
        this.round = round;
        this.total = total;
    }

    @NonNull
    static CycleProgress of(@NonNull FocusUiState state) {
        int round = Math.max(1, state.getCurrentCycle());
        int total = state.isInfiniteCycles() ? 0 : Math.max(1, state.getTotalCycles());
        if (total > 0) {
            round = Math.min(round, total);
        }
        int segments = total > 0 ? total : ENDLESS_BLOCK;
        int before = total > 0 ? round - 1 : (round - 1) % ENDLESS_BLOCK;
        boolean rest = state.isRest();
        // Parado, el reloj puede estar congelado en una ronda fallida: ese tramo no cuenta.
        float fraction = rest || state.isIdle() ? 0f : state.getProgress();
        return new CycleProgress(segments, rest ? before + 1 : before, fraction, round, total);
    }

    /** «2/4», o «2» sin límite. */
    @NonNull
    String label() {
        return total > 0 ? round + "/" + total : String.valueOf(round);
    }
}
