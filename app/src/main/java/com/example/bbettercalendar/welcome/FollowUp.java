package com.example.bbettercalendar.welcome;

import androidx.annotation.NonNull;

/**
 * Qué viene al acabar la primera sesión de quien ha pasado por la bienvenida. Puro. La cuenta va justo
 * después de la sesión, la complete o la corte; planear la siguiente, solo tras completarla.
 */
public final class FollowUp {

    public enum Next { NONE, ACCOUNT, PLAN }

    private FollowUp() { }

    /**
     * @param sessionEnded     ya ha acabado una sesión, de la forma que sea
     * @param sessionCompleted ha completado una concentración
     * @param canOfferAccount  hay cuentas en esta versión y no ha iniciado sesión
     */
    @NonNull
    public static Next next(boolean sessionEnded, boolean sessionCompleted, boolean canOfferAccount,
                            boolean accountOffered, boolean planOffered) {
        if (!sessionEnded) return Next.NONE;
        if (canOfferAccount && !accountOffered) return Next.ACCOUNT;
        return sessionCompleted && !planOffered ? Next.PLAN : Next.NONE;
    }
}
