package com.example.bbettercalendar.ui.focus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** {@link FocusFlame}: same picture as the approved prototype, inside the ring, no jumps. */
public class FocusFlameTest {

    private static final int N = FocusFlame.SIZE;
    private static final int[][] POINTS = {{48, 48}, {30, 40}, {60, 70}, {70, 30}, {20, 60}, {48, 16}};

    private final FocusFlame flame = new FocusFlame();

    private int[] render(double time) {
        byte[] out = new byte[N * N];
        flame.render(time, out);
        int[] values = new int[out.length];
        for (int i = 0; i < out.length; i++) {
            values[i] = out[i] & 0xFF;
        }
        return values;
    }

    private void assertMatchesPrototype(double time, int... expected) {
        int[] map = render(time);
        for (int p = 0; p < POINTS.length; p++) {
            assertEquals("t=" + time + " point " + p, expected[p],
                    map[POINTS[p][1] * N + POINTS[p][0]], 3);
        }
    }

    @Test
    public void matchesThePrototype() {
        // Values printed by glow.js of the prototype (variant "corona", tips 1.2) with the
        // size x1.15 and the fade from 0.6.
        assertMatchesPrototype(20, 255, 181, 139, 45, 12, 89);
        assertMatchesPrototype(75.5, 255, 149, 50, 61, 124, 45);
        assertMatchesPrototype(1500, 255, 130, 139, 59, 52, 4);
        assertEquals(0.7896f, FocusFlame.breath(20), 0.001f);
        assertEquals(0.1422f, FocusFlame.breath(1500), 0.001f);
    }

    @Test
    public void staysInsideTheRing() {
        int[] map = render(33);
        for (int i = 0; i < map.length; i++) {
            double r = Math.hypot((i % N + 0.5) / N * 2 - 1, (i / N + 0.5) / N * 2 - 1);
            if (r > 0.84) {
                assertEquals(0, map[i]);
            }
        }
    }

    @Test
    public void movesWithoutJumpsAlsoAfterHours() {
        // One frame at 30 fps and pace 1.35 is 0.045 s: no point may change by more than ~4 %. The
        // noise offsets wrap at 256 / 0.15 and 256 / 0.19 s, so the walk crosses both.
        double[] starts = {0, 256 / 0.19 - 1, 256 / 0.15 - 1, 6 * 3600};
        for (double start : starts) {
            int[] before = render(start);
            for (int f = 1; f <= 60; f++) {
                int[] after = render(start + f * 0.045);
                int biggest = 0;
                for (int i = 0; i < after.length; i++) {
                    biggest = Math.max(biggest, Math.abs(after[i] - before[i]));
                }
                assertTrue("jump of " + biggest + " at " + start + " frame " + f, biggest <= 10);
                before = after;
            }
        }
    }

    @Test
    public void breathStaysInRange() {
        for (double t = 0; t < 700; t += 0.1) {
            float b = FocusFlame.breath(t);
            assertTrue(b >= 0f && b <= 1f);
        }
    }
}
