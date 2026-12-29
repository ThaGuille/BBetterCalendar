package com.example.bbettercalendar.ui.home;

public final class FocusSessionConstants {

    public static final long FAIL_GRACE_MILLIS = 4000L;
    /** Modo ciclos: la ronda empezó sola con el usuario fuera; lo que tiene para volver antes de fallar. */
    public static final long ROUND_START_GRACE_MILLIS = 60_000L;
    /** El último aviso sale cuando queda esto de ese minuto. */
    public static final long ROUND_LAST_CALL_MILLIS = 20_000L;

    private FocusSessionConstants() {}
}
