package com.example.bbettercalendar.sound;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Process;

import androidx.annotation.NonNull;
import androidx.annotation.RawRes;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Un fragmento de res/raw que se descomprime en su propio hilo (unos 15 MB en memoria como mucho). Se
 * puede tocar lo que ya está listo sin esperar al resto: son miles de paquetes diminutos y entero tarda
 * varios segundos (35 s en el emulador). Usar los campos sólo cuando {@link #readyFrames()} no es 0.
 */
final class SoundClip {

    private static final long TIMEOUT_US = 10_000L;

    private final Context context;
    @RawRes private final int res;
    short[] pcm;
    int channels;
    int sampleRate;
    /** Se escribe después de las muestras: al ser volatile, quien lo lee ve también el array. */
    private volatile int ready;
    private volatile boolean done;
    private volatile boolean cancelled;
    private volatile Throwable error;

    SoundClip(@NonNull Context context, @RawRes int res) {
        this.context = context;
        this.res = res;
    }

    void start() {
        new Thread(this::run, "focus-sound-decode").start();
    }

    /** Suelta el descompresor; lo ya listo sigue valiendo. */
    void cancel() {
        cancelled = true;
    }

    /** Frames que ya se pueden tocar, desde el principio del fragmento. */
    int readyFrames() throws IOException {
        if (error != null) {
            throw new IOException("Could not decode", error);
        }
        return ready;
    }

    boolean isDone() {
        return done;
    }

    private void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT);
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try (AssetFileDescriptor file = context.getResources().openRawResourceFd(res)) {
            extractor.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
            MediaFormat format = extractor.getTrackFormat(0);
            extractor.selectTrack(0);
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            // Un segundo de margen: la duración es aproximada.
            pcm = new short[(int) (format.getLong(MediaFormat.KEY_DURATION) * sampleRate / 1_000_000L
                    + sampleRate) * channels];
            drain(extractor, codec);
            done = true;
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            error = e;
        } finally {
            if (codec != null) {
                codec.release();
            }
            extractor.release();
        }
    }

    private void drain(MediaExtractor extractor, MediaCodec codec) {
        int size = 0;
        boolean inputDone = false;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (!cancelled && (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) == 0) {
            // Todos los huecos libres de una vez, sin esperar la salida de cada paquete.
            while (!inputDone) {
                int in = codec.dequeueInputBuffer(0);
                if (in < 0) {
                    break;
                }
                int read = extractor.readSampleData(codec.getInputBuffer(in), 0);
                inputDone = read < 0;
                codec.queueInputBuffer(in, 0, Math.max(read, 0),
                        inputDone ? 0 : extractor.getSampleTime(),
                        inputDone ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                extractor.advance();
            }
            int out = codec.dequeueOutputBuffer(info, TIMEOUT_US);
            if (out >= 0) {
                ByteBuffer buffer = codec.getOutputBuffer(out);
                buffer.position(info.offset).limit(info.offset + info.size);
                int samples = Math.min(info.size / 2, pcm.length - size);
                buffer.order(ByteOrder.nativeOrder()).asShortBuffer().get(pcm, size, samples);
                size += samples;
                codec.releaseOutputBuffer(out, false);
                ready = size / channels;
            }
        }
    }
}
