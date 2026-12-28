package com.example.bbettercalendar.welcome;

import androidx.annotation.Nullable;

/** Paso 1 de la bienvenida. La respuesta cambia los permisos del paso 4 y lo que se hace en el 5. */
public enum WelcomeGoal {
    STUDY, PHONE, TASKS, PROJECT;

    @Nullable
    public static WelcomeGoal of(@Nullable String name) {
        for (WelcomeGoal goal : values()) if (goal.name().equals(name)) return goal;
        return null;
    }
}
