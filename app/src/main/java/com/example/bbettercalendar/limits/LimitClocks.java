package com.example.bbettercalendar.limits;

import java.time.ZoneId;

/**
 * Soporte estatico del reloj: reloj del sistema por defecto y sustitucion para depuracion.
 * El valor sustituido se publica con volatile: lo escribe el hilo principal (receptor de debug)
 * y lo leen servicios y alarmas en otros hilos.
 */
public final class LimitClocks {

    private static final LimitClock SYSTEM = new LimitClock() {
        @Override
        public long nowMillis() {
            return System.currentTimeMillis();
        }

        @Override
        public ZoneId zone() {
            return ZoneId.systemDefault();
        }
    };

    private static volatile LimitClock override;

    private LimitClocks() {
    }

    /** Reloj del sistema (instante real, zona actual del dispositivo). */
    public static LimitClock system() {
        return SYSTEM;
    }

    /** Reloj vigente: el sustituido si lo hay, si no el del sistema. */
    public static LimitClock current() {
        LimitClock o = override;
        return o != null ? o : SYSTEM;
    }

    /** Sustituye el reloj (depuracion). Null equivale a reset(). */
    public static void override(LimitClock clock) {
        override = clock;
    }

    /** Vuelve al reloj del sistema. */
    public static void reset() {
        override = null;
    }

    public static boolean isOverridden() {
        return override != null;
    }
}
