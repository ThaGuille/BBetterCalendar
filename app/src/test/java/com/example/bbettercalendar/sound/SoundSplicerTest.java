package com.example.bbettercalendar.sound;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

public class SoundSplicerTest {

    private static final int RATE = 1000;

    private static short[] noise(int samples) {
        Random random = new Random(3);
        short[] pcm = new short[samples];
        for (int i = 0; i < samples; i++) {
            pcm[i] = (short) (random.nextGaussian() * 3000);
        }
        return pcm;
    }

    private static double rms(short[] out, int from, int to) {
        double sum = 0;
        for (int i = from; i < to; i++) {
            sum += (double) out[i] * out[i];
        }
        return Math.sqrt(sum / (to - from));
    }

    @Test
    public void loudnessStaysEvenAcrossHundredsOfSplices() {
        SoundSplicer splicer = new SoundSplicer(noise(60 * RATE), 1, 60 * RATE, 6 * RATE, 2 * RATE, 1, new Random(1));
        short[] out = new short[3600 * RATE];
        splicer.render(out, out.length, 1f, 1f);
        double all = rms(out, 0, out.length);
        for (int s = 0; s < 3600; s++) {
            assertEquals("second " + s, all, rms(out, s * RATE, (s + 1) * RATE), all * 0.2);
        }
    }

    @Test
    public void blockSizeDoesNotChangeTheResult() {
        short[] pcm = noise(2 * 30 * RATE);
        SoundSplicer whole = new SoundSplicer(pcm, 2, pcm.length / 2, 6 * RATE, 2 * RATE, 1, new Random(5));
        SoundSplicer blocks = new SoundSplicer(pcm, 2, pcm.length / 2, 6 * RATE, 2 * RATE, 1, new Random(5));
        short[] a = new short[2 * 20 * RATE];
        whole.render(a, 20 * RATE, 1f, 1f);
        short[] b = new short[2 * 50];
        for (int i = 0; i < 20 * RATE / 50; i++) {
            blocks.render(b, 50, 1f, 1f);
            for (int k = 0; k < b.length; k++) {
                assertEquals(a[i * b.length + k], b[k]);
            }
        }
    }

    @Test
    public void joinsHaveNoJumps() {
        // Una onda lenta: entre dos muestras seguidas cambia muy poco, también en las uniones.
        short[] pcm = new short[60 * RATE];
        for (int i = 0; i < pcm.length; i++) {
            pcm[i] = (short) (10000 * Math.sin(2 * Math.PI * 2 * i / RATE));
        }
        SoundSplicer splicer = new SoundSplicer(pcm, 1, pcm.length, 6 * RATE, 2 * RATE, 1, new Random(2));
        short[] out = new short[600 * RATE];
        splicer.render(out, out.length, 1f, 1f);
        for (int i = 1; i < out.length; i++) {
            assertTrue("jump at " + i, Math.abs(out[i] - out[i - 1]) < 250);
        }
    }

    @Test
    public void steadyTonesKeepTheirLevelAcrossJoins() {
        // Como «Ondas alfa»: 191 Hz. Unido en cualquier punto, el tono se anularía en algunas uniones.
        short[] pcm = new short[60 * RATE];
        for (int i = 0; i < pcm.length; i++) {
            pcm[i] = (short) (10000 * Math.sin(2 * Math.PI * 191 * i / RATE));
        }
        SoundSplicer splicer = new SoundSplicer(pcm, 1, pcm.length, 6 * RATE, 2 * RATE, RATE, new Random(1));
        short[] out = new short[3600 * RATE];
        splicer.render(out, out.length, 1f, 1f);
        double tone = 10000 / Math.sqrt(2);
        for (int i = 0; i + 100 <= out.length; i += 100) {
            assertTrue("dip at " + i, rms(out, i, i + 100) > tone * 0.9);
        }
    }

    @Test
    public void joinStepLongerThanTheClipStillPlays() {
        SoundSplicer splicer = new SoundSplicer(noise(7 * RATE), 1, 7 * RATE, 6 * RATE, 2 * RATE, 30 * RATE, new Random(1));
        short[] out = new short[60 * RATE];
        splicer.render(out, out.length, 1f, 1f);
        assertTrue(rms(out, 50 * RATE, 60 * RATE) > 2000);
    }

    @Test
    public void playsWhileTheRestIsStillDecoding() {
        // Lo que aún no está listo vale 30000: no debe oírse nunca.
        short[] noise = noise(60 * RATE);
        short[] pcm = new short[60 * RATE];
        java.util.Arrays.fill(pcm, (short) 30000);
        int ready = RATE;
        System.arraycopy(noise, 0, pcm, 0, ready);
        SoundSplicer splicer = new SoundSplicer(pcm, 1, ready, 6 * RATE, 2 * RATE, 1, new Random(4));
        short[] block = new short[50];
        for (int i = 0; i < 300 * RATE / 50; i++) {
            int more = Math.min(pcm.length, ready + 100); // el doble de rápido de lo que suena
            System.arraycopy(noise, ready, pcm, ready, more - ready);
            ready = more;
            assertTrue(splicer.needs(50) <= ready);
            splicer.setReady(ready);
            splicer.render(block, 50, 1f, 1f);
            for (short sample : block) {
                assertTrue("block " + i, Math.abs(sample) < 25000);
            }
        }
    }

    @Test
    public void doesNotRepeatWithAFixedPeriod() {
        SoundSplicer splicer = new SoundSplicer(noise(60 * RATE), 1, 60 * RATE, 6 * RATE, 2 * RATE, 1, new Random(1));
        short[] first = new short[60 * RATE];
        short[] second = new short[60 * RATE];
        splicer.render(first, first.length, 1f, 1f);
        splicer.render(second, second.length, 1f, 1f);
        int equal = 0;
        for (int i = 0; i < first.length; i++) {
            equal += first[i] == second[i] ? 1 : 0;
        }
        assertTrue(equal < first.length / 100);
    }

    @Test
    public void gainRampsAndClipShorterThanAPieceWorks() {
        short[] pcm = new short[100];
        java.util.Arrays.fill(pcm, (short) 1000);
        SoundSplicer splicer = new SoundSplicer(pcm, 1, pcm.length, 6 * RATE, 2 * RATE, 1, new Random(1));
        short[] out = new short[50];
        splicer.render(out, 50, 0f, 1f);
        assertEquals(0, out[0]);
        assertNotEquals(0, out[49]);
        splicer.render(new short[1000], 1000, 1f, 1f);
    }

    @Test
    public void soundKeysAreUniqueAndUnknownFallsBack() {
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (FocusSound sound : FocusSound.values()) {
            assertTrue(keys.add(sound.key));
            assertEquals(sound, FocusSound.fromKey(sound.key));
            assertTrue(sound.fadeSeconds * 2 <= sound.pieceSeconds);
        }
        assertEquals(FocusSound.AMBIENT, FocusSound.fromKey(null));
        assertEquals(FocusSound.AMBIENT, FocusSound.fromKey("gone"));
    }
}
