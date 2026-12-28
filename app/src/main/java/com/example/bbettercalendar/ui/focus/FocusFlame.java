package com.example.bbettercalendar.ui.focus;

import androidx.annotation.NonNull;

import java.util.Arrays;

/**
 * Shape of the living light behind the Focus timer («Llamarada», prototype «Foco de luz animado»): a
 * blurred star of eight tongues that sway like flames. The wave is born in the centre and travels out
 * to the tips; each tongue grows and shrinks at its own pace.
 *
 * <p>Pure math, no Android: {@link #render} fills a small {@link #SIZE} x {@link #SIZE} alpha map
 * (0..255) that {@link FocusRingView} scales up and tints. It allocates nothing per call. The numbers
 * are the ones approved in the prototype; {@code FocusFlameTest} pins them to its output.
 */
final class FocusFlame {

    /** Side of the alpha map. The shape is a blur, so a small map scaled up is enough. */
    static final int SIZE = 96;
    /** Length of the tips chosen by the user on the prototype (1 = its default). */
    private static final float TIPS = 1.2f;
    /** Size of the whole light over the prototype, asked for by the user after seeing it in the app. */
    private static final float SCALE = 1.15f;

    private static final double TAU = Math.PI * 2;
    private static final int TONGUES = 8;

    /** The light fades out between these radii (1 = edge of the box), before the ring at 0.874. */
    private static final float FADE_START = 0.6f;
    private static final float FADE_END = 0.84f;

    private static final int ANGLES = 360;
    private static final int FALL_STEPS = 512;
    /** exp(-4.2 q^2) is under 1/255 of the peak from here on. */
    private static final float FALL_MAX_Q2 = 1.5f;
    /** Period of the noise lattice: its time offset wraps here, so floats stay precise for hours. */
    private static final int NOISE_PERIOD = 256;

    /** The two waves are smooth: they are computed on this coarse polar grid and interpolated. */
    private static final int GRID_ANGLES = 64;
    private static final int GRID_RADII = 16;
    private static final int GRID_ROW = GRID_ANGLES + 1;

    private static final int[] PERM = permutation();
    /** Profile of one tongue by angular distance to its axis, one entry per angle step. */
    private static final float[] TONGUE = tongueProfile();
    private static final float[] FALL = fallProfile();

    // Points inside the light only (one entry each): index in the map, polar coordinates, fade.
    private final int[] index;
    private final float[] radius;
    private final float[] angle;
    private final float[] fade;
    /** Cell of the polar grid under each point and the position inside it (0..1). */
    private final int[] cell;
    private final float[] cellAngle;
    private final float[] cellRadius;

    private final float[] gridCos = new float[GRID_ANGLES];
    private final float[] gridSin = new float[GRID_ANGLES];
    private final float[] curl = new float[GRID_ROW * (GRID_RADII + 1)];
    private final float[] lick = new float[GRID_ROW * (GRID_RADII + 1)];

    /** Reach of the light by angle, rebuilt on every frame. */
    private final float[] reach = new float[ANGLES + 1];

    FocusFlame() {
        int count = 0;
        for (int i = 0; i < SIZE * SIZE; i++) {
            if (radiusAt(i) < FADE_END) {
                count++;
            }
        }
        index = new int[count];
        radius = new float[count];
        angle = new float[count];
        fade = new float[count];
        cell = new int[count];
        cellAngle = new float[count];
        cellRadius = new float[count];
        for (int a = 0; a < GRID_ANGLES; a++) {
            gridCos[a] = (float) Math.cos(a * TAU / GRID_ANGLES);
            gridSin[a] = (float) Math.sin(a * TAU / GRID_ANGLES);
        }
        int p = 0;
        for (int i = 0; i < SIZE * SIZE; i++) {
            double r = radiusAt(i);
            if (r >= FADE_END) {
                continue;
            }
            double u = coordinate(i % SIZE);
            double v = coordinate(i / SIZE);
            double a = Math.atan2(v, u) / TAU;
            a = a < 0 ? a + 1 : a;
            index[p] = i;
            radius[p] = (float) r;
            angle[p] = (float) (a * ANGLES);
            int column = Math.min(GRID_ANGLES - 1, (int) (a * GRID_ANGLES));
            int row = Math.min(GRID_RADII - 1, (int) (r / FADE_END * GRID_RADII));
            cell[p] = row * GRID_ROW + column;
            cellAngle[p] = (float) (a * GRID_ANGLES - column);
            cellRadius[p] = (float) (r / FADE_END * GRID_RADII - row);
            fade[p] = 1f - smoothstep((float) ((r - FADE_START) / (FADE_END - FADE_START)));
            p++;
        }
    }

    /**
     * Breathing of the whole light at {@code time} (s), 0..1. Two slow waves that do not fit into each
     * other, so no two breaths are quite the same.
     */
    static float breath(double time) {
        return (float) (0.5 + 0.5 * (0.72 * Math.sin(TAU * time / 9)
                + 0.28 * Math.sin(TAU * time / 14.6 + 1.3)));
    }

    /** Fills {@code out} (SIZE * SIZE, row by row) with the light at {@code time} seconds. */
    void render(double time, @NonNull byte[] out) {
        buildReach(time);
        buildWaves(time);
        float bendScale = (float) (0.95f * TIPS * ANGLES / TAU);
        for (int p = 0; p < index.length; p++) {
            float r = radius[p];
            float bend = bendScale * r * wave(curl, p);
            float q = r / (SCALE * reachAt(angle[p] + bend) * (1f + 0.42f * TIPS * r * wave(lick, p)));
            out[index[p]] = (byte) Math.round(255f * fall(q * q) * fade[p]);
        }
    }

    /** The waves that sway the tongues and stretch them; both travel outwards. */
    private void buildWaves(double time) {
        float curlShift = (float) ((time * 0.15) % NOISE_PERIOD);
        float lickShift = (float) ((time * 0.19) % NOISE_PERIOD);
        for (int row = 0; row <= GRID_RADII; row++) {
            float r = FADE_END * row / GRID_RADII;
            int start = row * GRID_ROW;
            for (int a = 0; a < GRID_ANGLES; a++) {
                float c = gridCos[a];
                float s = gridSin[a];
                curl[start + a] = noise(c * 1.05f + 7f, s * 1.05f + 3f, r * 1.9f - curlShift);
                lick[start + a] = noise(c * 1.5f - 5f, s * 1.5f + 9f, r * 1.8f - lickShift + 40f);
            }
            curl[start + GRID_ANGLES] = curl[start];
            lick[start + GRID_ANGLES] = lick[start];
        }
    }

    private float wave(float[] grid, int p) {
        int i = cell[p];
        float w = cellAngle[p];
        return mix(mix(grid[i], grid[i + 1], w), mix(grid[i + GRID_ROW], grid[i + GRID_ROW + 1], w),
                cellRadius[p]);
    }

    private void buildReach(double time) {
        Arrays.fill(reach, 0f);
        for (int i = 0; i < TONGUES; i++) {
            double axis = i * TAU / TONGUES + 0.2 * Math.sin(i * 5.1) - time * TAU / 420
                    + 0.12 * Math.sin(TAU * time / (11 + i * 1.3) + i * 1.7);
            float length = (float) (0.55
                    + 0.45 * Math.sin(TAU * time / (6.8 + (i * 3 % TONGUES) * 1.1) + i * 2.6));
            float offset = wrap((float) ((-axis / TAU) % 1.0) * ANGLES);
            for (int a = 0; a < ANGLES; a++) {
                reach[a] += length * lookup(TONGUE, wrap(a + offset));
            }
        }
        for (int a = 0; a < ANGLES; a++) {
            reach[a] = 0.6f + 0.84f * TIPS * reach[a];
        }
        reach[ANGLES] = reach[0];
    }

    private float reachAt(float a) {
        return lookup(reach, wrap(a));
    }

    // ------------------------------------------------------------------ tables

    private static double coordinate(int cell) {
        return (cell + 0.5) / SIZE * 2 - 1;
    }

    private static double radiusAt(int i) {
        return Math.hypot(coordinate(i % SIZE), coordinate(i / SIZE));
    }

    private static float[] tongueProfile() {
        float[] table = new float[ANGLES + 1];
        for (int a = 0; a <= ANGLES; a++) {
            double d = 2 * Math.sin(a * TAU / ANGLES / 2);
            table[a] = (float) Math.exp(-(Math.sqrt(d * d + 0.013) - 0.114) / 0.18);
        }
        return table;
    }

    private static float[] fallProfile() {
        float[] table = new float[FALL_STEPS + 1];
        for (int i = 0; i <= FALL_STEPS; i++) {
            table[i] = (float) Math.exp(-4.2 * FALL_MAX_Q2 * i / FALL_STEPS);
        }
        return table;
    }

    private static float fall(float q2) {
        return q2 >= FALL_MAX_Q2 ? 0f : lookup(FALL, q2 / FALL_MAX_Q2 * FALL_STEPS);
    }

    private static float lookup(float[] table, float position) {
        int i = (int) position;
        if (i >= table.length - 1) {
            return table[table.length - 1];
        }
        return table[i] + (table[i + 1] - table[i]) * (position - i);
    }

    /** Angle steps into 0..ANGLES. */
    private static float wrap(float a) {
        float w = a % ANGLES;
        return w < 0 ? w + ANGLES : w;
    }

    private static float smoothstep(float x) {
        float c = Math.max(0f, Math.min(1f, x));
        return c * c * (3f - 2f * c);
    }

    // ------------------------------------------------------------------ Perlin noise, fixed seed

    private static int[] permutation() {
        int[] a = new int[256];
        for (int i = 0; i < 256; i++) {
            a[i] = i;
        }
        int seed = 20261227;
        for (int i = 255; i > 0; i--) {
            seed = seed * 1103515245 + 12345;
            int j = (seed >>> 8) % (i + 1);
            int swap = a[i];
            a[i] = a[j];
            a[j] = swap;
        }
        int[] table = new int[512];
        for (int i = 0; i < 512; i++) {
            table[i] = a[i & 255];
        }
        return table;
    }

    private static int floor(float x) {
        int i = (int) x;
        return x < i ? i - 1 : i;
    }

    private static float ease(float t) {
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    private static float mix(float a, float b, float w) {
        return a + (b - a) * w;
    }

    private static float gradient(int hash, float x, float y, float z) {
        int h = hash & 15;
        float u = h < 8 ? x : y;
        float v = h < 4 ? y : h == 12 || h == 14 ? x : z;
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    /** Smooth noise, about -1..1, with period NOISE_PERIOD on each axis. */
    private static float noise(float px, float py, float pz) {
        int fx = floor(px);
        int fy = floor(py);
        int fz = floor(pz);
        float x = px - fx;
        float y = py - fy;
        float z = pz - fz;
        int cx = fx & 255;
        int cy = fy & 255;
        int cz = fz & 255;
        float u = ease(x);
        float v = ease(y);
        float w = ease(z);
        int a = PERM[cx] + cy;
        int aa = PERM[a] + cz;
        int ab = PERM[a + 1] + cz;
        int b = PERM[cx + 1] + cy;
        int ba = PERM[b] + cz;
        int bb = PERM[b + 1] + cz;
        float near = mix(
                mix(gradient(PERM[aa], x, y, z), gradient(PERM[ba], x - 1, y, z), u),
                mix(gradient(PERM[ab], x, y - 1, z), gradient(PERM[bb], x - 1, y - 1, z), u), v);
        float far = mix(
                mix(gradient(PERM[aa + 1], x, y, z - 1), gradient(PERM[ba + 1], x - 1, y, z - 1), u),
                mix(gradient(PERM[ab + 1], x, y - 1, z - 1), gradient(PERM[bb + 1], x - 1, y - 1, z - 1), u),
                v);
        return mix(near, far, w);
    }
}
