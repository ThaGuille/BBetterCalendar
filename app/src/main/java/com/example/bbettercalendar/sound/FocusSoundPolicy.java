package com.example.bbettercalendar.sound;

/**
 * Cuándo suena y cuándo se tiene el foco de audio. El foco se pide al empezar la primera concentración
 * y se conserva en pausas y descansos hasta el final de la sesión: así, aunque no esté sonando, una
 * llamada, otro reproductor o unos auriculares desenchufados se siguen notando. Java puro.
 */
final class FocusSoundPolicy {

    enum Focus {
        NONE,
        HELD,
        /** Lo tiene otra app un momento (una llamada); volverá. */
        INTERRUPTED
    }

    boolean enabled;
    /** Hay una sesión en marcha, aunque esté en pausa o en descanso. */
    boolean sessionLive;
    /** La concentración está corriendo. */
    boolean concentrating;
    Focus focus = Focus.NONE;

    boolean needsFocus() {
        return enabled && sessionLive && concentrating && focus == Focus.NONE;
    }

    boolean releasesFocus() {
        return focus != Focus.NONE && !(enabled && sessionLive);
    }

    boolean plays() {
        return enabled && sessionLive && concentrating && focus == Focus.HELD;
    }
}
