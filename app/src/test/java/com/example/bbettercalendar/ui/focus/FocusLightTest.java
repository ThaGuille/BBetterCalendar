package com.example.bbettercalendar.ui.focus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FocusLightTest {

    private static final float FRAME_S = 1f / 30f;
    private static final float EPS = 1e-4f;

    /** A light already settled on these values, as after a while on screen. */
    private static FocusLight settledAt(boolean rest, float progress) {
        FocusLight light = new FocusLight();
        light.setRest(rest);
        light.setMoving(true);
        light.setProgress(progress);
        light.jumpToTargets();
        return light;
    }

    private static void pause(FocusLight light) {
        light.setPaused(true);
        light.setMoving(false);
    }

    /** Frames until settled; fails if it takes more than {@code maxSeconds}. */
    private static void run(FocusLight light, float maxSeconds) {
        for (float t = 0; t < maxSeconds && !light.settled(); t += FRAME_S) {
            light.step(FRAME_S);
            assertFalse(Float.isNaN(light.level() + light.pace() + light.sageMix()
                    + light.centreAlpha()));
        }
        assertTrue(light.settled());
    }

    /** Largest change of the centre alpha between two frames over three seconds. */
    private static float largestFrameStep(FocusLight light) {
        float largest = 0f;
        float previous = light.centreAlpha();
        for (int i = 0; i < 90; i++) {
            light.step(FRAME_S);
            largest = Math.max(largest, Math.abs(light.centreAlpha() - previous));
            previous = light.centreAlpha();
        }
        return largest;
    }

    @Test
    public void pause_dimsTheLightToAThirdAndStopsTheFlame() {
        FocusLight light = settledAt(false, 0.5f);
        pause(light);
        assertFalse(light.settled());
        run(light, 5f);
        assertEquals(1f / 3f, light.level(), 0.005f);
        assertEquals(0f, light.pace(), 0.005f);
        assertEquals(0.45f, light.arcAlpha(), EPS);
    }

    @Test
    public void pausedRest_dimsTooAndStaysSage() {
        FocusLight light = settledAt(true, 0.5f);
        pause(light);
        run(light, 5f);
        assertEquals(1f / 3f, light.level(), 0.005f);
        assertEquals(1f, light.sageMix(), EPS);
        assertEquals(0f, light.pace(), 0.005f);
        assertEquals(0.45f, light.arcAlpha(), EPS);
    }

    @Test
    public void resume_bringsBackTheFullLightAndThePace() {
        for (boolean rest : new boolean[]{false, true}) {
            FocusLight light = settledAt(rest, 0.5f);
            pause(light);
            light.jumpToTargets();
            light.setPaused(false);
            light.setMoving(true);
            run(light, 5f);
            assertEquals(1f, light.level(), 0.005f);
            assertEquals(rest ? FocusLight.PACE_REST : FocusLight.PACE_FOCUS, light.pace(), 0.005f);
            assertEquals(1f, light.arcAlpha(), EPS);
        }
    }

    @Test
    public void restAfterAFullRing_theCentreDoesNotJump() {
        FocusLight light = settledAt(false, 1f);
        assertEquals(0.45f, light.centreAlpha(), EPS);
        light.setProgress(0.05f);
        light.setRest(true);
        assertEquals(0.45f, light.centreAlpha(), EPS);
        assertTrue(largestFrameStep(light) < 0.03f);
        assertEquals(0.24f, light.centreAlpha(), 0.005f);
    }

    /** Sin descanso, o al parar a medias: en reposo el progreso cae sin cambiar de color. */
    @Test
    public void idleAfterASession_theCentreDoesNotJump() {
        for (float progress : new float[]{1f, 0.5f}) {
            FocusLight light = settledAt(false, progress);
            float before = light.centreAlpha();
            light.setProgress(0f);
            light.setMoving(false);
            assertEquals(before, light.centreAlpha(), EPS);
            assertTrue(largestFrameStep(light) < 0.03f);
            assertEquals(0.18f, light.centreAlpha(), 0.005f);
        }
    }

    /** El progreso solo, sin cambio de modo, tambien mantiene los fotogramas hasta llegar. */
    @Test
    public void aProgressChangeAlone_isNotSettledUntilItReachesTheLight() {
        FocusLight light = settledAt(false, 0f);
        light.setMoving(false);
        light.jumpToTargets();
        light.setProgress(0.8f);
        assertFalse(light.settled());
        run(light, 5f);
        assertEquals(0.18f + 0.27f * 0.8f, light.centreAlpha(), 0.005f);
    }

    @Test
    public void animationsOff_jumpsStraightToTheValues() {
        FocusLight light = settledAt(false, 1f);
        light.setProgress(0.05f);
        light.setRest(true);
        pause(light);
        light.jumpToTargets();
        assertTrue(light.settled());
        assertEquals(1f / 3f, light.level(), EPS);
        assertEquals(0f, light.pace(), EPS);
        assertEquals(1f, light.sageMix(), EPS);
        assertEquals(0.24f, light.centreAlpha(), EPS);
    }
}
