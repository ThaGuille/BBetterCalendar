package com.example.bbettercalendar.sound;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Process;
import android.util.Log;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.util.Random;

/**
 * Un sonido sonando, en su propio hilo: descomprime el fragmento, entra con un fundido y sigue hasta
 * {@link #fadeOut()}. De un solo uso; cambiar de sonido es apagar uno y arrancar otro.
 */
final class SoundPlayback implements Runnable {

    private static final String TAG = "SoundPlayback";
    static final AudioAttributes ATTRIBUTES = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build();
    private static final int BLOCKS_PER_SECOND = 20;
    private static final float FADE_IN_SECONDS = 1.5f;
    private static final float FADE_OUT_SECONDS = 0.8f;
    private static final int BUFFER_MILLIS = 300;

    private final Context context;
    private final FocusSound sound;
    private final Runnable onFailed;
    private volatile boolean stopping;

    /** @param onFailed llamado desde el hilo del sonido si no puede sonar o se corta */
    SoundPlayback(@NonNull Context context, @NonNull FocusSound sound, @NonNull Runnable onFailed) {
        this.context = context;
        this.sound = sound;
        this.onFailed = onFailed;
    }

    void start() {
        new Thread(this, "focus-sound").start();
    }

    void fadeOut() {
        stopping = true;
    }

    @Override
    public void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        try {
            play(SoundClip.decode(context, sound.rawRes, () -> stopping));
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            if (!stopping) {
                Log.w(TAG, "Could not play " + sound, e);
                onFailed.run();
            }
        }
    }

    private void play(SoundClip clip) throws IOException {
        int mask = clip.channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
        int minBytes = AudioTrack.getMinBufferSize(clip.sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT);
        int bytes = Math.max(minBytes, clip.sampleRate * clip.channels * 2 * BUFFER_MILLIS / 1000);
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(ATTRIBUTES)
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(clip.sampleRate)
                        .setChannelMask(mask)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bytes)
                .build();
        try {
            SoundSplicer splicer = new SoundSplicer(clip.pcm, clip.channels,
                    sound.pieceSeconds * clip.sampleRate, sound.fadeSeconds * clip.sampleRate,
                    sound.steadyTones ? clip.sampleRate : 1, new Random());
            int frames = clip.sampleRate / BLOCKS_PER_SECOND;
            short[] block = new short[frames * clip.channels];
            float gain = 0f;
            track.play();
            Log.i(TAG, "Playing " + sound + ", " + clip.pcm.length / clip.channels / clip.sampleRate + " s, "
                    + clip.sampleRate + " Hz, " + clip.channels + " ch");
            while (!stopping || gain > 0f) {
                float target = stopping
                        ? Math.max(0f, gain - 1f / (FADE_OUT_SECONDS * BLOCKS_PER_SECOND))
                        : Math.min(1f, gain + 1f / (FADE_IN_SECONDS * BLOCKS_PER_SECOND));
                splicer.render(block, frames, gain, target);
                gain = target;
                if (track.write(block, 0, block.length) < 0) {
                    throw new IOException("AudioTrack write failed");
                }
            }
            // release() corta lo que quede en el búfer: se deja sonar el final del fundido.
            track.stop();
            Thread.sleep(bytes * 1000L / (clip.sampleRate * clip.channels * 2L));
            Log.i(TAG, "Stopped " + sound);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            track.release();
        }
    }
}
