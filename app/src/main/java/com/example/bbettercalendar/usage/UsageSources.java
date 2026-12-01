package com.example.bbettercalendar.usage;

/**
 * Punto de sustitucion de la fuente de uso para depuracion (nulo por defecto). Lo escribe el
 * receptor de debug (hilo principal) y lo leen el servicio de accesibilidad y las alarmas en otros
 * hilos: el valor se publica con volatile.
 */
public final class UsageSources {

    private static volatile UsageSource override;

    private UsageSources() {
    }

    /** Fuente vigente: la sustituida si la hay, si no la real recibida. */
    public static UsageSource current(UsageSource real) {
        UsageSource o = override;
        return o != null ? o : real;
    }

    /** Sustituye la fuente real (depuracion). Null equivale a reset(). */
    public static void override(UsageSource source) {
        override = source;
    }

    /** Vuelve a la fuente real. */
    public static void reset() {
        override = null;
    }

    public static boolean isOverridden() {
        return override != null;
    }
}
