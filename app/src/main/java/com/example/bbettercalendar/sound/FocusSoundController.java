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

    private final FocusSoundPolicy policy = new FocusSoundPolicy();
    private FocusSound sound;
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
        policy.enabled = prefs.getBoolean(KEY_ENABLED, false);
        sound = FocusSound.fromKey(prefs.getString(KEY_SOUND, null));
        state.setValue(new State(policy.enabled, sound));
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
        setEnabled(!policy.enabled);
    }

    /** Elegir un sonido también lo activa. */
    @MainThread
    public void select(@NonNull FocusSound chosen) {
        sound = chosen;
        setEnabled(true);
    }

    /**
     * La sesión avisa en cada transición.
     *
     * @param live          hay sesión, aunque esté en pausa o en descanso
     * @param concentrating la concentración está corriendo
     */
    @MainThread
    public void setSession(boolean live, boolean concentrating) {
        policy.sessionLive = live;
        policy.concentrating = concentrating;
        sync();
    }

    private void setEnabled(boolean on) {
        policy.enabled = on;
        prefs.edit().putBoolean(KEY_ENABLED, on).putString(KEY_SOUND, sound.key).apply();
        state.setValue(new State(on, sound));
        sync();
    }

    private void sync() {
        if (policy.releasesFocus()) {
            releaseFocus();
        }
        if (policy.needsFocus()) {
            requestFocus();
        }
        if (!policy.plays()) {
            stopPlayback();
        } else if (playback == null || playing != sound) {
            stopPlayback();
            startPlayback();
        }
    }

    private void startPlayback() {
        SoundPlayback[] self = new SoundPlayback[1];
        self[0] = new SoundPlayback(context, sound, () -> main.post(() -> onPlaybackFailed(self[0])));
        playback = self[0];
        playing = sound;
        wakeLock.acquire(WAKE_LOCK_MILLIS);
        playback.start();
    }

    private void stopPlayback() {
        if (playback == null) {
            return;
        }
        playback.fadeOut();
        playback = null;
        playing = null;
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
        if (policy.focus == FocusSoundPolicy.Focus.NONE) {
            return; // aviso que ya estaba en cola al soltar el foco
        }
        if (change == AudioManager.AUDIOFOCUS_GAIN) {
            policy.focus = FocusSoundPolicy.Focus.HELD;
            sync();
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            policy.focus = FocusSoundPolicy.Focus.INTERRUPTED;
            sync();
        } else if (change == AudioManager.AUDIOFOCUS_LOSS) {
            setEnabled(false);
        }
        // LOSS_TRANSIENT_CAN_DUCK: desde API 26 el sistema baja el volumen él solo.
    }

    @SuppressWarnings("deprecation")
    private void requestFocus() {
        int result;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(SoundPlayback.ATTRIBUTES)
                    .setOnAudioFocusChangeListener(focusListener, main)
                    .setAcceptsDelayedFocusGain(true)
                    .build();
            focusRequest = request;
            result = audio.requestAudioFocus(request);
        } else {
            result = audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN);
        }
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            policy.focus = FocusSoundPolicy.Focus.HELD;
        } else if (result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
            // Hay una llamada en curso: el sistema avisa con AUDIOFOCUS_GAIN cuando acabe.
            policy.focus = FocusSoundPolicy.Focus.INTERRUPTED;
        } else {
            focusRequest = null; // se vuelve a intentar en la próxima transición
            return;
        }
        // Mientras se tiene el foco, no sólo sonando: desenchufar en un descanso también cuenta.
        ContextCompat.registerReceiver(context, noisyReceiver,
                new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @SuppressLint("NewApi") // focusRequest sólo existe desde API 26
    @SuppressWarnings("deprecation")
    private void releaseFocus() {
        policy.focus = FocusSoundPolicy.Focus.NONE;
        context.unregisterReceiver(noisyReceiver);
        if (focusRequest != null) {
            audio.abandonAudioFocusRequest((AudioFocusRequest) focusRequest);
            focusRequest = null;
        } else {
            audio.abandonAudioFocus(focusListener);
        }
    }
}
