package com.example.bbettercalendar.ui.social;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Cómo quiere entrar quien ya lo ha elegido en la oferta de cuenta: la puerta de edad y la hoja «Únete» no se
 * lo vuelven a preguntar.
 */
public enum JoinMethod {
    ASK, GOOGLE, EMAIL;

    /** Argumento (String) de {@code navigation_age_gate} y {@code navigation_join_friends}. */
    public static final String ARG = "method";

    @NonNull
    static JoinMethod of(@Nullable String name) {
        for (JoinMethod method : values()) if (method.name().equals(name)) return method;
        return ASK;
    }
}
