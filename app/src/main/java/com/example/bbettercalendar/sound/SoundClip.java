package com.example.bbettercalendar.sound;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import androidx.annotation.NonNull;
import androidx.annotation.RawRes;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/** Un fragmento de res/raw descomprimido entero en memoria (unos 15 MB como mucho). */
final class SoundClip {

    private static final long TIMEOUT_US = 10_000L;

    /** Deja de descomprimir a medias si el sonido ya no hace falta. */
    interface Cancelled {
        boolean isCancelled();
    }

    final short[] pcm;
    final int channels;
    final int sampleRate;

    private SoundClip(short[] pcm, int channels, int sampleRate) {
        this.pcm = pcm;
        this.channels = channels;
        this.sampleRate = sampleRate;
    }

    /** Fuera del hilo principal. */
    @NonNull
    static SoundClip decode(@NonNull Context context, @RawRes int res, @NonNull Cancelled cancelled)
            throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try (AssetFileDescriptor file = context.getResources().openRawResourceFd(res)) {
            extractor.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
            MediaFormat format = extractor.getTrackFormat(0);
            extractor.selectTrack(0);
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
            return drain(extractor, codec, format, cancelled);
        } finally {
            if (codec != null) {
                codec.release();
            }
            extractor.release();
        }
    }

    private static SoundClip drain(MediaExtractor extractor, MediaCodec codec, MediaFormat format,
                                   Cancelled cancelled) throws IOException {
        int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        long durationUs = format.containsKey(MediaFormat.KEY_DURATION)
                ? format.getLong(MediaFormat.KEY_DURATION) : 0L;
        short[] pcm = new short[(int) (durationUs * rate / 1_000_000L + rate) * channels];
        int size = 0;
        boolean inputDone = false;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) == 0) {
            if (cancelled.isCancelled()) {
                throw new IOException("Cancelled");
            }
            if (!inputDone) {
                int in = codec.dequeueInputBuffer(TIMEOUT_US);
                if (in >= 0) {
                    int read = extractor.readSampleData(codec.getInputBuffer(in), 0);
                    inputDone = read < 0;
                    codec.queueInputBuffer(in, 0, Math.max(read, 0),
                            inputDone ? 0 : extractor.getSampleTime(),
                            inputDone ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                    extractor.advance();
                }
            }
            int out = codec.dequeueOutputBuffer(info, TIMEOUT_US);
            if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                channels = codec.getOutputFormat().getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                rate = codec.getOutputFormat().getInteger(MediaFormat.KEY_SAMPLE_RATE);
            } else if (out >= 0) {
                ByteBuffer buffer = codec.getOutputBuffer(out);
                buffer.position(info.offset).limit(info.offset + info.size);
                int samples = info.size / 2;
                if (size + samples > pcm.length) {
                    pcm = Arrays.copyOf(pcm, Math.max(size + samples, pcm.length + pcm.length / 2));
                }
                buffer.order(ByteOrder.nativeOrder()).asShortBuffer().get(pcm, size, samples);
                size += samples;
                codec.releaseOutputBuffer(out, false);
            }
        }
        return new SoundClip(size == pcm.length ? pcm : Arrays.copyOf(pcm, size), channels, rate);
    }
}
