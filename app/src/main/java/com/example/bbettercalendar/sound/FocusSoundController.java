package com.example.bbettercalendar.sound;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * Sonido de fondo de Focus: recuerda si está activado y cuál es (apagado de fábrica), y suena sólo con
 * la concentración en marcha, nunca en pausa ni en el descanso. Todo en el hilo principal; el audio va
 * en el hilo de {@link SoundPlayback}.
 *
 * <p>Una llamada lo calla y vuelve al acabar. Si otra app se queda con el audio (Spotify, un vídeo) o se
 * desconectan los auriculares, se desactiva y el icono lo enseña: no vuelve hasta que se pulse.
 */
@Singleton
public final class FocusSoundController {

    /** Lo que pinta la pantalla. */
    public static final class State {
        public final boolean enabled;
        @NonNull public final FocusSound sound;

        State(boolean enabled, @NonNull FocusSound sound) {
            this.enabled = enabled;
            this.sound = sound;
        }
    }

    private static final String FILE = "bb_focus_sound";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_SOUND = "sound";
    // Sólo una red de seguridad: se suelta al parar el sonido.
    private static final long WAKE_LOCK_MILLIS = 6 * 60 * 60 * 1000L;

    private final Context context;
    private final SharedPreferences prefs;
    private final AudioManager audio;
    private final PowerManager.WakeLock wakeLock;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final AudioManager.OnAudioFocusChangeListener focusListener = this::onAudioFocusChange;
    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent intent) {
            setEnabled(false);
        }
    };

    private boolean enabled;
    private FocusSound sound;
    private boolean concentrating;
    private boolean hasFocus;
    /** Otra app tiene el audio un momento (una llamada). */
    private boolean interrupted;
    @Nullable private SoundPlayback playback;
    @Nullable private FocusSound playing;
    /** AudioFocusRequest; Object porque la clase no existe antes de API 26. */
    @Nullable private Object focusRequest;

    @Inject
    public FocusSoundController(@ApplicationContext Context context) {
        this.context = context;
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bbetter:focus-sound");
        wakeLock.setReferenceCounted(false);
        enabled = prefs.getBoolean(KEY_ENABLED, false);
        sound = FocusSound.fromKey(prefs.getString(KEY_SOUND, null));
        state.setValue(new State(enabled, sound));
    }

    public LiveData<State> getState() {
        return state;
    }

    /** Para el tipo del servicio en primer plano ({@code HomeForegroundService}). */
    public static boolean isEnabled(@NonNull Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false);
    }

    @MainThread
    public void toggle() {
        setEnabled(!enabled);
    }

    /** Elegir un sonido también lo activa. */
    @MainThread
    public void select(@NonNull FocusSound chosen) {
        sound = chosen;
        setEnabled(true);
    }

    /** La sesión avisa en cada transición: true sólo con la concentración corriendo. */
    @MainThread
    public void setConcentrating(boolean running) {
        if (concentrating != running) {
            concentrating = running;
            sync();
        }
    }

    private void setEnabled(boolean on) {
        enabled = on;
        prefs.edit().putBoolean(KEY_ENABLED, on).putString(KEY_SOUND, sound.key).apply();
        state.setValue(new State(on, sound));
        sync();
    }

    private void sync() {
        if (!enabled || !concentrating) {
            stopPlayback();
            releaseFocus();
            return;
        }
        if (interrupted) {
            stopPlayback();
            return;
        }
        if (playback != null && playing == sound) {
            return;
        }
        // Denegado (una llamada en curso): se vuelve a intentar en la próxima transición o toque.
        if (!hasFocus && !requestFocus()) {
            return;
        }
        stopPlayback();
        startPlayback();
    }

    private void startPlayback() {
        SoundPlayback[] self = new SoundPlayback[1];
        self[0] = new SoundPlayback(context, sound, () -> main.post(() -> onPlaybackFailed(self[0])));
        playback = self[0];
        playing = sound;
        wakeLock.acquire(WAKE_LOCK_MILLIS);
        ContextCompat.registerReceiver(context, noisyReceiver,
                new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        playback.start();
    }

    private void stopPlayback() {
        if (playback == null) {
            return;
        }
        playback.fadeOut();
        playback = null;
        playing = null;
        context.unregisterReceiver(noisyReceiver);
        if (wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    private void onPlaybackFailed(SoundPlayback failed) {
        if (playback == failed) {
            setEnabled(false);
        }
    }

    private void onAudioFocusChange(int change) {
        if (change == AudioManager.AUDIOFOCUS_GAIN) {
            interrupted = false;
            sync();
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            interrupted = true;
            sync();
        } else if (change == AudioManager.AUDIOFOCUS_LOSS) {
            setEnabled(false);
        }
        // LOSS_TRANSIENT_CAN_DUCK: desde API 26 el sistema baja el volumen él solo.
    }

    @SuppressWarnings("deprecation")
    private boolean requestFocus() {
        int result;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(SoundPlayback.ATTRIBUTES)
                    .setOnAudioFocusChangeListener(focusListener, main)
                    .build();
            focusRequest = request;
            result = audio.requestAudioFocus(request);
        } else {
            result = audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN);
        }
        hasFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return hasFocus;
    }

    @SuppressLint("NewApi") // focusRequest sólo existe desde API 26
    @SuppressWarnings("deprecation")
    private void releaseFocus() {
        interrupted = false;
        if (!hasFocus) {
            return;
        }
        hasFocus = false;
        if (focusRequest != null) {
            audio.abandonAudioFocusRequest((AudioFocusRequest) focusRequest);
            focusRequest = null;
        } else {
            audio.abandonAudioFocus(focusListener);
        }
    }
}
