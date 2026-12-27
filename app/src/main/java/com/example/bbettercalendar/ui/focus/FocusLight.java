package com.example.bbettercalendar.ui.focus;

/**
 * Valores de la luz del centro de {@link FocusRingView}: brillo, velocidad de la llama, mezcla
 * ámbar/salvia y la copia del progreso que aclara el centro. Cada uno va hacia su objetivo (según
 * descanso, pausa, movimiento y progreso) con {@link #step(float)}. Java puro, probado en la JVM.
 */
final class FocusLight {

    /** Arc and light of a paused session (the arc as the play button, RingButtonView). */
    static final float PAUSED_ARC_ALPHA = 0.45f;
    static final float PAUSED_LIGHT_LEVEL = 1f / 3f;
    /** Alpha of the amber centre at the start of a session and on a full ring. */
    static final float AMBER_ALPHA_START = 0.18f;
    static final float AMBER_ALPHA_FULL = 0.45f;
    /** Alpha of the sage centre while resting (steady). */
    static final float SAGE_ALPHA = 0.24f;
    /** Seconds of flame per second of clock, while concentrating (chosen by the user) and resting. */
    static final float PACE_FOCUS = 1.35f;
    static final float PACE_REST = PACE_FOCUS * 0.7f;
    /** Time constant (s) of the changes: pause, resume, rest, end of a phase. */
    private static final float SETTLE_S = 0.6f;
    private static final float SETTLED = 0.004f;

    private boolean rest;
    private boolean paused;
    private boolean moving;
    private float progress;

    private float level = 1f;
    private float pace = 0f;
    private float sageMix = 0f;
    /** Copy of the progress for the brightness only: the arc is drawn with the real one. */
    private float lightProgress = 0f;

    void setRest(boolean value) {
        rest = value;
    }

    void setPaused(boolean value) {
        paused = value;
    }

    void setMoving(boolean value) {
        moving = value;
    }

    /** Fraction of the ring, 0..1. */
    void setProgress(float fraction) {
        progress = fraction;
    }

    float level() {
        return level;
    }

    float pace() {
        return pace;
    }

    float sageMix() {
        return sageMix;
    }

    float arcAlpha() {
        return paused ? PAUSED_ARC_ALPHA : 1f;
    }

    /** Alpha of the centre of the light, before the brightness and the breathing. */
    float centreAlpha() {
        float amber = AMBER_ALPHA_START + (AMBER_ALPHA_FULL - AMBER_ALPHA_START) * lightProgress;
        return amber + (SAGE_ALPHA - amber) * sageMix;
    }

    private float targetLevel() {
        return paused ? PAUSED_LIGHT_LEVEL : 1f;
    }

    private float targetPace() {
        return !moving ? 0f : rest ? PACE_REST : PACE_FOCUS;
    }

    private float targetSageMix() {
        return rest ? 1f : 0f;
    }

    /** Eases towards the targets over {@code seconds} of clock. */
    void step(float seconds) {
        float ease = 1f - (float) Math.exp(-seconds / SETTLE_S);
        level += (targetLevel() - level) * ease;
        pace += (targetPace() - pace) * ease;
        sageMix += (targetSageMix() - sageMix) * ease;
        lightProgress += (progress - lightProgress) * ease;
    }

    boolean settled() {
        return Math.abs(targetLevel() - level) < SETTLED
                && Math.abs(targetPace() - pace) < SETTLED
                && Math.abs(targetSageMix() - sageMix) < SETTLED
                && Math.abs(progress - lightProgress) < SETTLED;
    }

    void jumpToTargets() {
        level = targetLevel();
        pace = targetPace();
        sageMix = targetSageMix();
        lightProgress = progress;
    }
}
