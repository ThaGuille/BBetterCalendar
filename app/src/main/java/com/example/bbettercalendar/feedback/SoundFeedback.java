package com.example.bbettercalendar.feedback;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;
import android.util.Log;

import com.example.bbettercalendar.R;

/**
 * Tiny SoundPool wrapper for UI feedback sounds.
 *
 * tap, start, stop y success se generan con .claude/scripts/gen_ui_sounds.py (--style cambia el
 * timbre). Salen por USAGE_ASSISTANCE_SONIFICATION: con el móvil en silencio no suenan.
 * El interruptor «Efectos de sonido» (FeedbackPrefs) los apaga todos, cadenas incluidas.
 */
public final class SoundFeedback {

    private static final String TAG = "SoundFeedback";
    private static final int MAX_STREAMS = 4;
    private static final long SUCCESS_GAP_MS = 1500;

    private static SoundFeedback instance;

    private final FeedbackPrefs prefs;
    private final SoundPool pool;
    private final int tapId;
    private final int successId;
    private final int startId;
    private final int stopId;
    /** Cuándo sonó el último success: la celebración y el evento de fin de sesión lo piden a la vez. */
    private long lastSuccessAt = -SUCCESS_GAP_MS;
    // Cadenas de Focus (FocusChains): entrada con el candado y salida. Se generan con
    // .claude/scripts/gen_focus_chain_sounds.py; el estéreo lleva ya la panorámica de cada esquina.
    private final int chainsLockId;
    private final int chainsReleaseId;
    /** Pedido antes de que SoundPool terminara de cargarlo (el primer toque): suena al cargar. */
    private int pendingId;
    /** Stream de cadenas sonando: uno nuevo corta el anterior (bloquear y soltar seguidos). */
    private int chainsStream;

    private SoundFeedback(Context context) {
        prefs = FeedbackPrefs.from(context);
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        this.pool = new SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(attrs)
                .build();
        pool.setOnLoadCompleteListener((p, id, status) -> {
            if (status == 0 && id == pendingId) {
                pendingId = 0;
                play(id);
            }
        });
        tapId = pool.load(context, R.raw.tap, 1);
        successId = pool.load(context, R.raw.success, 1);
        startId = pool.load(context, R.raw.start, 1);
        stopId = pool.load(context, R.raw.stop, 1);
        chainsLockId = pool.load(context, R.raw.focus_chains_lock, 1);
        chainsReleaseId = pool.load(context, R.raw.focus_chains_release, 1);
    }

    public static synchronized SoundFeedback get(Context context) {
        if (instance == null) {
            instance = new SoundFeedback(context.getApplicationContext());
        }
        return instance;
    }

    public void playTap() { play(tapId); }

    public void playSuccess() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastSuccessAt < SUCCESS_GAP_MS) return;
        lastSuccessAt = now;
        play(successId);
    }

    public void playStart() { play(startId); }
    public void playStop() { play(stopId); }

    /** Las cadenas de Focus entran y el candado se cierra (1,7 s). */
    public void playChainsLock() { playChains(chainsLockId); }

    /** Las cadenas de Focus se retiran (0,6 s). */
    public void playChainsRelease() { playChains(chainsReleaseId); }

    private void playChains(int id) {
        if (chainsStream != 0) {
            pool.stop(chainsStream);
        }
        chainsStream = play(id);
    }

    /** Returns the stream id, or 0 when nothing played. */
    private int play(int id) {
        if (!prefs.isSoundEffectsEnabled()) {
            pendingId = 0;
            return 0;
        }
        try {
            int stream = pool.play(id, 1f, 1f, 1, 0, 1f);
            pendingId = stream == 0 ? id : 0;
            return stream;
        } catch (Exception e) {
            Log.w(TAG, "SoundPool play failed", e);
            return 0;
        }
    }
}
