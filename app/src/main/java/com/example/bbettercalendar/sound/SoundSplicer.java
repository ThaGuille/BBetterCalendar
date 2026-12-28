package com.example.bbettercalendar.sound;

import androidx.annotation.NonNull;

import java.util.Random;

/**
 * Convierte un fragmento corto en un sonido sin fin: toca un trozo al azar y, antes de que acabe, lo
 * funde con otro del mismo fragmento. El fundido es de potencia constante (coseno / seno), así que el
 * volumen no baja en la unión. Java puro; un solo hilo.
 */
final class SoundSplicer {

    private static final int CURVE_STEPS = 4096;
    private static final int PICK_TRIES = 20;
    private static final float[] CURVE = new float[CURVE_STEPS + 1];

    static {
        for (int i = 0; i <= CURVE_STEPS; i++) {
            CURVE[i] = (float) Math.sin(i * Math.PI / 2 / CURVE_STEPS);
        }
    }

    private final short[] pcm;
    private final int channels;
    private final int piece;
    private final int fade;
    private final int joinStep;
    /** Último comienzo posible de un trozo, en frames. */
    private int maxStart;
    private final Random random;

    private int start;
    private int next;
    private int position;

    /**
     * @param pcm      muestras intercaladas del fragmento
     * @param ready    frames de pcm ya descomprimidos; ver {@link #setReady}
     * @param piece    frames de cada trozo (se recorta si el fragmento es más corto)
     * @param fade     frames del fundido (como mucho la mitad del trozo)
     * @param joinStep el trozo entrante empieza a un múltiplo de estos frames del saliente; 1 = donde sea.
     *                 Con tonos fijos, su periodo común: si no, en la unión se anularían entre sí
     */
    SoundSplicer(@NonNull short[] pcm, int channels, int ready, int piece, int fade, int joinStep,
                 @NonNull Random random) {
        int frames = pcm.length / channels;
        if (frames < 2) {
            throw new IllegalArgumentException("Empty sound");
        }
        this.pcm = pcm;
        this.channels = channels;
        this.piece = Math.min(piece, frames);
        this.fade = Math.max(1, Math.min(fade, this.piece / 2));
        this.joinStep = Math.max(1, joinStep);
        this.random = random;
        setReady(ready);
        this.start = random.nextInt(maxStart + 1);
    }

    /** Se está descomprimiendo mientras suena: los trozos nuevos sólo salen de lo que ya está listo. */
    void setReady(int frames) {
        maxStart = Math.max(0, frames - piece);
    }

    /** Frames que tienen que estar listos para tocar los siguientes {@code frames}. */
    int needs(int frames) {
        return start + Math.min(piece, position + frames);
    }

    /** Los siguientes {@code frames} frames, multiplicados por una ganancia que va de from a to. */
    void render(@NonNull short[] out, int frames, float from, float to) {
        int fadeAt = piece - fade;
        for (int f = 0; f < frames; f++) {
            if (position >= piece) {
                // El trozo entrante ya ha sonado durante todo el fundido.
                start = next;
                position = fade;
            }
            if (position == fadeAt) {
                next = pick(start); // lo más tarde posible: habrá más donde elegir
            }
            float gain = from + (to - from) * f / frames;
            int a = (start + position) * channels;
            if (position < fadeAt) {
                for (int c = 0; c < channels; c++) {
                    out[f * channels + c] = clip(pcm[a + c] * gain);
                }
            } else {
                int k = position - fadeAt;
                int step = (int) ((long) k * CURVE_STEPS / fade);
                float in = CURVE[step] * gain;
                float outgoing = CURVE[CURVE_STEPS - step] * gain;
                int b = (next + k) * channels;
                for (int c = 0; c < channels; c++) {
                    out[f * channels + c] = clip(pcm[a + c] * outgoing + pcm[b + c] * in);
                }
            }
            position++;
        }
    }

    /** Otro comienzo, a más de medio trozo del actual si el fragmento da para ello. */
    private int pick(int current) {
        // Mismo punto del periodo que el saliente cuando empieza el fundido.
        int offset = (current + piece - fade) % joinStep;
        if (offset > maxStart) {
            return current; // fragmento demasiado corto para elegir
        }
        int candidate = offset;
        for (int i = 0; i < PICK_TRIES; i++) {
            candidate = offset + joinStep * random.nextInt((maxStart - offset) / joinStep + 1);
            if (Math.abs(candidate - current) >= piece / 2) {
                break;
            }
        }
        return candidate;
    }

    private static short clip(float sample) {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sample));
    }
}
