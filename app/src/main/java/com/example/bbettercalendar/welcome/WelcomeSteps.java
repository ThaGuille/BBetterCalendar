package com.example.bbettercalendar.welcome;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Orden de los pasos de la bienvenida. Puro. La portada no cuenta en la barra de progreso. */
public final class WelcomeSteps {

    public enum Step { COVER, GOAL, DAYS, HOUR, PERMISSIONS, START }

    /** Pasos numerados (todos menos la portada). */
    public static final int COUNT = Step.values().length - 1;

    private WelcomeSteps() { }

    @NonNull
    public static Step next(@NonNull Step step) {
        Step[] all = Step.values();
        return all[Math.min(step.ordinal() + 1, all.length - 1)];
    }

    /** null en la portada: atrás sale de la app (o de la bienvenida, si se está repasando). */
    @Nullable
    public static Step previous(@NonNull Step step) {
        return step == Step.COVER ? null : Step.values()[step.ordinal() - 1];
    }

    /** 1..{@link #COUNT}; 0 en la portada. */
    public static int number(@NonNull Step step) {
        return step.ordinal();
    }

    /** El paso guardado, o la portada si no se reconoce o le falta el objetivo que los demás necesitan. */
    @NonNull
    public static Step restore(@Nullable String saved, boolean hasGoal) {
        for (Step step : Step.values()) {
            if (!step.name().equals(saved)) continue;
            return step.ordinal() > Step.GOAL.ordinal() && !hasGoal ? Step.GOAL : step;
        }
        return Step.COVER;
    }
}
