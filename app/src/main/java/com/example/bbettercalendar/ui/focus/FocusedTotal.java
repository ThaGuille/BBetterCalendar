package com.example.bbettercalendar.ui.focus;

/**
 * Lo concentrado de verdad en la sesión en curso, para «Ciclo completado»: el plan de una tarea no mide lo que
 * los ajustes. Puro.
 */
final class FocusedTotal {

    private long millis;
    private long finishedCycle;

    long millis() {
        return millis;
    }

    void restore(long saved) {
        millis = saved;
    }

    void add(long focusedMillis) {
        millis += focusedMillis;
    }

    /** Empieza el plan de una tarea: los ciclos vuelven a cero, y los minutos con ellos. */
    void planStarted() {
        millis = 0L;
    }

    /** Tras cada transición: parado y sin ciclos no queda sesión que contar. */
    void settle(boolean stopped, int cycles, boolean hasPlan) {
        if (stopped && cycles == 0 && !hasPlan) millis = 0L;
    }

    void finished(int cycles) {
        finishedCycle = cycles <= 0 ? 0L : (millis + cycles - 1) / cycles;
    }

    /** Media por ciclo de la última sesión acabada, o {@code configured} si no hay ninguna. */
    long finishedCycle(long configured) {
        return finishedCycle > 0L ? finishedCycle : configured;
    }
}
