package com.example.bbettercalendar.ui.focus;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import com.example.bbettercalendar.blocking.AccessibilityConsent;
import com.example.bbettercalendar.blocking.BlockingSettings;
import com.example.bbettercalendar.blocking.FocusBlockState;
import com.example.bbettercalendar.configuration.Configuration;
import com.example.bbettercalendar.configuration.ConfigurationManager;
import com.example.bbettercalendar.helpers.FormatHelper;
import com.example.bbettercalendar.notifications.FocusRunningFlag;
import com.example.bbettercalendar.notifications.focus.FocusCompleteNotifier;
import com.example.bbettercalendar.notifications.focus.FocusFailNotifier;
import com.example.bbettercalendar.notifications.focus.FocusOngoingNotification;
import com.example.bbettercalendar.notifications.focus.FocusPhaseAlarm;
import com.example.bbettercalendar.notifications.focus.FocusPhaseEndNotifier;
import com.example.bbettercalendar.social.SocialFeature;
import com.example.bbettercalendar.social.presence.PresencePublisher;
import com.example.bbettercalendar.stats.AutoCompletedTask;
import com.example.bbettercalendar.stats.FocusAttributionRepository;
import com.example.bbettercalendar.stats.FocusSessionRepository;
import com.example.bbettercalendar.ui.common.SingleEvent;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.Settings;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.Snapshot;
import com.example.bbettercalendar.ui.focus.FocusTimerStateMachine.State;
import com.example.bbettercalendar.ui.home.FocusSessionConstants;
import com.example.bbettercalendar.ui.home.FocusTarget;
import com.example.bbettercalendar.sound.FocusSound;
import com.example.bbettercalendar.sound.FocusSoundController;
import com.example.bbettercalendar.feedback.SoundFeedback;
import com.example.bbettercalendar.ui.home.HomeForegroundService;
import com.example.bbettercalendar.welcome.WelcomePrefs;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import javax.inject.Inject;

import dagger.Lazy;
import dagger.hilt.android.lifecycle.HiltViewModel;
import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * The single Pomodoro session of the app (migración visual, u2). <b>Activity-scoped</b>: get it
 * with {@code new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class)} so Home
 * and the Focus screen share one timer. Owns the {@link FocusTimerStateMachine}, its 1 s ticker,
 * the 🚫 block-mode flag, the background-fail grace period and the {@link SavedStateHandle}
 * persistence (end instant, not ticks). All public methods: main thread only.
 *
 * <p>The grace period ({@link BackgroundGrace}) is fed by {@link FocusBackgroundObserver}, a
 * <b>process-level</b> observer (u14): only the whole app going to background counts, never
 * in-app navigation or opening another of the app's activities. Turning the screen off does not
 * count either ({@link #screenReceiver}).
 */
@HiltViewModel
public class FocusSessionViewModel extends ViewModel implements FocusTimerStateMachine.Listener,
        FocusBackgroundObserver.Listener, FocusPhaseAlarm.LiveSession {

    private static final String TAG = "FocusSessionViewModel";
    private static final long TICK_MILLIS = 1000L;

    // SavedStateHandle keys (survive process death). The countdown is stored as its end instant
    // on SystemClock.elapsedRealtime(), never as accumulated ticks.
    private static final String KEY_STATE = "bb_focus_state";
    /** Con qué sesión casa el estado de {@link FocusAwayLedger}, que sigue al día en segundo plano. */
    private static final String KEY_OWNER = "bb_focus_owner";
    private static final String KEY_REMAINING = "bb_focus_remaining_millis";
    private static final String KEY_ENDS_AT = "bb_focus_ends_at_elapsed";
    private static final String KEY_COUNTDOWN = "bb_focus_countdown_millis";
    private static final String KEY_SESSION = "bb_focus_session_millis";
    private static final String KEY_CYCLES = "bb_focus_cycles_completed";
    private static final String KEY_FOCUSED = "bb_focus_session_focused_millis";
    private static final String KEY_BLOCK_ARMED = "bb_focus_block_mode_armed";
    private static final String KEY_ARMED_BEFORE_TASK = "bb_focus_armed_before_task";
    private static final String KEY_FOCUS_PAUSES = "bb_focus_pause_count";
    private static final String KEY_LIMITED_PAUSE_END = "bb_focus_limited_pause_ends_at";
    private static final String KEY_LIMITED_PAUSE_ACTIVE = "bb_focus_limited_pause_active";
    // Rediseño de Proyectos (u4): bloques del plan de una tarea y la tarea ligada (FocusTarget).
    private static final String KEY_PLAN_BLOCKS = "bb_focus_plan_blocks";
    private static final String KEY_PLAN_INDEX = "bb_focus_plan_index";
    private static final String KEY_TARGET = "bb_focus_target";
    private static final String TARGET_ENTRY = "entryId";
    private static final String TARGET_TITLE = "title";
    private static final String TARGET_GOAL = "goal";
    private static final String TARGET_ATTRIBUTED = "attributed";
    private static final String TARGET_BLOCK = "blockOnFocus";
    private static final String TARGET_PROJECT = "projectId";
    private static final String TARGET_PROJECT_NAME = "projectName";
    private static final String TARGET_PROJECT_ICON = "projectIconKey";
    private static final String TARGET_PROJECT_COLOR = "projectColorIndex";
    private static final long MINUTE_MILLIS = 60_000L;
    /** Aviso previo al fin de la pausa del modo bloqueo. */
    private static final long PAUSE_WARNING_MILLIS = MINUTE_MILLIS;
    /** «Queda 1 minuto de descanso» no sale si, por llegar tarde, ya queda menos de esto. */
    private static final long BREAK_WARNING_TOO_LATE_MILLIS = 30_000L;
    /** Salir justo cuando la ronda arranca sola: el proceso tarda ~700 ms en contar como en segundo plano. */
    private static final long ROUND_START_RACE_MILLIS = 2_000L;
    /** Al desbloquear, lo que tarda en saberse si BBetter era la app que estaba delante. */
    private static final long UNLOCK_SETTLE_MILLIS = 1_500L;

    private final SavedStateHandle savedState;
    private final ConfigurationManager configurationManager;
    private final FocusSessionRepository repository;
    private final FocusFailNotifier focusFailNotifier;
    private final FocusAttributionRepository focusAttributionRepository;
    private final FocusCompleteNotifier focusCompleteNotifier;
    private final Context appContext;
    private final AccessibilityConsent accessibilityConsent;
    // Al aceptar (o al leer de la base) el texto que cuenta el bloqueo de Focus, el 🚫 pasa a bloquear.
    private final Observer<Boolean> consentObserver = accepted -> onTransition();
    // F4-u3: presencia en directo (03 §8). Lazy y tras el flag: en release nunca se crea ni toca Firebase.
    private final Lazy<PresencePublisher> presence;
    private final FocusSoundController sound;
    private final WelcomePrefs welcome;
    // Forever: the sound also turns itself off (headphones unplugged, another player) with the screen off.
    private final Observer<FocusSoundController.State> soundObserver = state -> refreshServiceType();
    private final FocusTimerStateMachine machine;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final MutableLiveData<FocusUiState> uiState = new MutableLiveData<>();
    private final MutableLiveData<SingleEvent<Long>> focusCompleted = new MutableLiveData<>();
    private final MutableLiveData<SingleEvent<Integer>> cycleCompleted = new MutableLiveData<>();
    private final MutableLiveData<SingleEvent<Boolean>> sessionFailed = new MutableLiveData<>();
    // Rediseño de Proyectos (D-P12, decisión d3): una tarea con «Bloqueo al enfocar» empezó sin el
    // permiso de accesibilidad; la pantalla Focus enseña una vez la explicación existente.
    private final MutableLiveData<SingleEvent<Boolean>> blockUnavailable = new MutableLiveData<>();
    /** Pomodoros seguidos por los que proponer el modo ciclos; null = nada que proponer ahora. */
    private final MutableLiveData<Integer> cycleOffer = new MutableLiveData<>();
    private final CycleOffer offer;
    /** Estado tras la última transición, para saber cuándo empieza una concentración. */
    private State lastState = State.STOPPED;

    // Rediseño de Proyectos (§3.5, D-P12): arranca las sesiones de tarea y es el dueño del 🚫 (el que
    // armó una tarea vuelve a como estaba al acabar su sesión). Java puro, con tests JVM.
    private final TaskFocusStarter starter;
    // Arranque diferido de «Focus this» de Home mientras se leen los minutos de la tarea: cualquier
    // otro arranque o cancelación lo invalida.
    private int startToken;
    private final BackgroundGrace grace;
    private final FocusAwayLedger awayLedger;
    private final FocusBackgroundObserver backgroundObserver;
    // u13: el servicio en primer plano sigue a la SESIÓN (≠ STOPPED), no a la pantalla visible.
    // Antes lo arrancaba/paraba HomeFragment en onStart/onStop; Home ya no está a la vista
    // mientras corre la sesión (Play navega a Focus).
    private boolean foregroundServiceOn;

    private final FocusedTotal focused = new FocusedTotal();

    // El aviso de «queda un minuto de pausa» ya salió en esta pausa.
    private boolean pauseWarned;

    private final Runnable tick = this::onTick;

    // Modo ciclos: la última ronda que empezó sola (para los textos de sus avisos) y cuándo.
    private FocusPhaseAlarm.Plan startedRound = FocusPhaseAlarm.Plan.NONE;
    private long roundStartedAt = -ROUND_START_RACE_MILLIS;
    /** Hora de reloj a la que falla la ronda si el usuario no vuelve. */
    private long graceDeadlineWall;
    // El aviso de «queda un minuto de descanso» ya salió (o no hizo falta) en este descanso.
    private boolean breakWarned;
    private final Runnable comeBackNotice = () -> postRoundNotice(FocusPhaseAlarm.Notice.ROUND_COME_BACK);
    private final Runnable lastCallNotice = () -> postRoundNotice(FocusPhaseAlarm.Notice.ROUND_LAST_CALL);

    // Apagar la pantalla nunca es fallo: la gracia espera a que el móvil se desbloquee.
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            boolean wasArmed = grace.isArmed();
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                grace.onScreenOff();
                if (wasArmed && grace.isRoundStartedAway()) {
                    FocusPhaseEndNotifier.holdRound(appContext, startedRound);
                }
            } else if (Intent.ACTION_USER_PRESENT.equals(action) || isDeviceInUse()) {
                // SCREEN_ON sólo cuenta si no hay pantalla de bloqueo que pasar.
                grace.onUnlocked(shouldArmGrace());
                if (!wasArmed && grace.isArmed() && grace.isRoundStartedAway()) {
                    handler.postDelayed(comeBackNotice, UNLOCK_SETTLE_MILLIS);
                }
            }
        }
    };

    @Inject
    public FocusSessionViewModel(SavedStateHandle savedState,
                                 ConfigurationManager configurationManager,
                                 FocusSessionRepository repository,
                                 FocusFailNotifier focusFailNotifier,
                                 FocusAttributionRepository focusAttributionRepository,
                                 FocusCompleteNotifier focusCompleteNotifier,
                                 @ApplicationContext Context appContext,
                                 AccessibilityConsent accessibilityConsent,
                                 Lazy<PresencePublisher> presence,
                                 FocusSoundController sound,
                                 WelcomePrefs welcome) {
        this.savedState = savedState;
        this.presence = presence;
        this.sound = sound;
        this.welcome = welcome;
        sound.getState().observeForever(soundObserver);
        this.configurationManager = configurationManager;
        this.repository = repository;
        this.focusFailNotifier = focusFailNotifier;
        this.focusAttributionRepository = focusAttributionRepository;
        this.focusCompleteNotifier = focusCompleteNotifier;
        this.appContext = appContext;
        this.accessibilityConsent = accessibilityConsent;
        this.machine = new FocusTimerStateMachine(
                SystemClock::elapsedRealtime, this::currentSettings, this);
        this.starter = new TaskFocusStarter(machine, this::currentSettings,
                new TaskFocusStarter.BlockAccess() {
                    @Override
                    public boolean isAvailable() {
                        return accessibilityConsent.mayArmFocusBlock(appContext);
                    }

                    @Override
                    public void onUnavailable() {
                        blockUnavailable.setValue(new SingleEvent<>(Boolean.TRUE));
                    }
                });
        this.awayLedger = FocusAwayLedger.from(appContext);
        this.offer = CycleOffer.from(appContext);
        this.grace = new BackgroundGrace(new BackgroundGrace.Scheduler() {
            @Override
            public void postDelayed(@NonNull Runnable task, long delayMillis) {
                handler.postDelayed(task, delayMillis);
                graceDeadlineWall = System.currentTimeMillis() + delayMillis;
                if (delayMillis > FocusSessionConstants.ROUND_LAST_CALL_MILLIS) {
                    handler.postDelayed(lastCallNotice,
                            delayMillis - FocusSessionConstants.ROUND_LAST_CALL_MILLIS);
                }
                awayLedger.onGraceStarted(graceDeadlineWall,
                        FocusTarget.getEntryId(),
                        FormatHelper.millisToMinutes((int) machine.getCurrentFocusElapsedMillis()),
                        machine.getFocusPauseCount());
            }

            @Override
            public void cancel(@NonNull Runnable task) {
                handler.removeCallbacks(task);
                handler.removeCallbacks(comeBackNotice);
                handler.removeCallbacks(lastCallNotice);
                awayLedger.onGraceStopped();
            }
        }, FocusSessionConstants.FAIL_GRACE_MILLIS, this::isDeviceInUse, this::onGraceExpired);
        repository.refreshToday();
        restoreFromSavedState();
        // u14: gracia a nivel de PROCESO (ver FocusBackgroundObserver): sólo cuenta que la app
        // entera pase a segundo plano, no navegar dentro de ella ni abrir otra de sus Activities.
        backgroundObserver = FocusBackgroundObserver.get();
        backgroundObserver.addListener(this);
        registerScreenReceiver();
        // Plan sistema-notificaciones (B.1): la alarma de fin de fase hace avanzar ESTA sesión.
        FocusPhaseAlarm.attach(this);
        accessibilityConsent.focusAccepted().observeForever(consentObserver);
    }

    // ============================================================================ public API

    /** Timer render state; emits every second while running and on every transition. */
    public LiveData<FocusUiState> getUiState() {
        return uiState;
    }

    /** One-shot: a concentration countdown completed (payload = its length in millis). */
    public LiveData<SingleEvent<Long>> getFocusCompletedEvents() {
        return focusCompleted;
    }

    /** One-shot: all N configured cycles are done (payload = cycles). Old "cycle finished" popup. */
    public LiveData<SingleEvent<Integer>> getCycleCompletedEvents() {
        return cycleCompleted;
    }

    /** One-shot: the session failed because the app stayed in background past the grace period. */
    public LiveData<SingleEvent<Boolean>> getSessionFailedEvents() {
        return sessionFailed;
    }

    /** Today's fail count (Focus screen). */
    public LiveData<Integer> getTodayFails() {
        return repository.getTodayFails();
    }

    /** Today's studied time in millis (Focus "Today" strip); null until the first read. */
    public LiveData<Integer> getTodayTimeStudiedMillis() {
        return repository.getTodayTimeStudiedMillis();
    }

    /** Days with a pomodoro this month, emitted only when today's first one completes. */
    public LiveData<Integer> getFirstFocusOfDay() {
        return repository.getFirstFocusOfDay();
    }

    /** Main thread: after showing the first-focus celebration. */
    public void clearFirstFocusOfDay() {
        repository.clearFirstFocusOfDay();
    }

    /** The task that just reached its target (null when nothing is pending). */
    public LiveData<AutoCompletedTask> getAutoCompletedTask() {
        return focusAttributionRepository.getAutoCompletedTask();
    }

    /**
     * The screen gave the in-app feedback for an auto-completed task: fire the fallback
     * notification, unbind {@link FocusTarget} and clear the pending event. The timer keeps its task
     * when it already belongs to another one (the user switched, or this was pending from before).
     */
    public void onAutoCompletedTaskShown(@NonNull AutoCompletedTask task) {
        focusCompleteNotifier.fire(task.title);
        FocusTarget.clearIf(task.entryId);
        focusAttributionRepository.clearAutoCompletedTask();
    }

    /**
     * One-shot (rediseño de Proyectos, D-P12): a task with «Bloqueo al enfocar» started while the
     * accessibility service is off, so the session runs unarmed; Focus shows the explanation once.
     */
    public LiveData<SingleEvent<Boolean>> getBlockUnavailableEvents() {
        return blockUnavailable;
    }

    /** Pomodoros seguidos por los que se propone el modo ciclos, durante el descanso; null = no proponer. */
    public LiveData<Integer> getCycleOffer() {
        return cycleOffer;
    }

    /**
     * Turns cycle mode on in the middle of the rest: the pomodoros already done in a row are its first
     * rounds. With a task in progress its own blocks are the rounds, so {@code moreRounds} is not used.
     */
    public void acceptCycleOffer(int moreRounds) {
        Configuration config = configurationManager.getConfiguration();
        config.setHomeIsAutoCycle(true);
        if (!machine.hasPlan()) {
            int done = Math.max(1, offer.inARow());
            config.setHomeIsInfiniteCycleEnabled(false);
            config.setHomeNumberOfCycles(done + Math.max(1, moreRounds));
            // El descanso en curso cierra la última hecha.
            machine.joinCycle(done - 1);
            focused.restore(offer.focusedMillis());
        }
        configurationManager.updateConfiguration(config);
        onTransition();
    }

    /** @param refused «Ahora no»; false si solo cerró la hoja */
    public void declineCycleOffer(boolean refused) {
        offer.mute(LocalDate.now().toString(), refused);
        cycleOffer.setValue(null);
    }

    /**
     * Rediseño de Proyectos (§3.5): enfoca una tarea. Sólo con la sesión parada: liga
     * {@link FocusTarget} a la tarea y arranca sus ciclos (D-P11, {@link TaskCyclePlan} con la
     * configuración del temporizador) desde lo que ya lleva; sin meta, o con la meta ya alcanzada, una
     * sesión de la duración configurada ligada a ella. Con «Bloqueo al enfocar» arma el bloqueo si el
     * servicio de accesibilidad está activo; si no, empieza sin él y emite
     * {@link #getBlockUnavailableEvents()}.
     *
     * @return false, sin cambiar nada, si ya hay una sesión en marcha
     */
    public boolean startTaskFocus(@NonNull TaskFocusRequest request) {
        // TaskFocusStarter: con la sesión en marcha devuelve false sin tocar nada.
        if (!starter.startTaskFocus(request)) {
            return false;
        }
        startToken++; // invalida un «Focus this» de Home aún leyendo minutos
        if (machine.hasPlan()) focused.planStarted();
        onTransition();
        SoundFeedback.get(appContext).playStart(); // Proyectos, calendario y aviso: ninguno lo pide aparte
        return true;
    }

    /**
     * Play/pause button. In block mode a concentration can be paused once, for
     * {@link TaskFocusStarter#BLOCK_PAUSE_MILLIS}; after that this keeps it running (check
     * {@link #isPauseSpent()} first to tell the user).
     *
     * @return true if running afterwards (play the start sound), else paused
     */
    public boolean toggle() {
        boolean running = starter.toggle();
        onTransition();
        return running;
    }

    /** Minutes of the first concentration a task with this goal would run ({@link TaskFocusStarter#begin}). */
    public int firstBlockMinutes(int goalMinutes, int attributedMinutes) {
        return starter.firstBlockMinutes(goalMinutes, attributedMinutes);
    }

    /** Starts a concentration of the configured length. No-op unless idle. */
    public boolean start() {
        boolean started = machine.startFocus(currentSettings().focusMillis);
        onTransition();
        return started;
    }

    /**
     * "Focus this": starts a session bound to {@link FocusTarget} if idle. A target with a goal runs
     * its cycles from the minutes it already has (rediseño de Proyectos, D-P11): when FocusTarget
     * does not carry them (the old {@code set(id, title, targetMinutes)}), they are read off the main
     * thread and the session starts as soon as they arrive (tens of ms; returns true meanwhile).
     * Without a goal, a concentration of the configured length. A running session is not touched
     * (it is attributed to the target when it completes).
     */
    public boolean startBoundFocusIfIdle() {
        if (machine.getState() != State.STOPPED) {
            return false;
        }
        int entryId = FocusTarget.getEntryId();
        int goal = FocusTarget.getTargetMinutes();
        boolean blockOnFocus = FocusTarget.isBlockOnFocus();
        if (entryId == 0 || goal <= 0 || FocusTarget.isAttributedMinutesKnown()) {
            return beginTaskSession(goal, FocusTarget.getAttributedMinutes(), blockOnFocus);
        }
        int token = ++startToken;
        repository.loadAttributedMinutes(entryId, attributed -> handler.post(() -> {
            // Nada cambió entretanto: ni otro arranque, ni cancelar, ni otra tarea ligada.
            if (token != startToken || machine.getState() != State.STOPPED
                    || FocusTarget.getEntryId() != entryId) {
                return;
            }
            beginTaskSession(goal, attributed, blockOnFocus);
        }));
        return true;
    }

    /**
     * Arranca la sesión de la tarea ya ligada en {@link FocusTarget}: sus ciclos si le falta meta, si
     * no una concentración de la duración configurada; arma el bloqueo si la tarea lo pide.
     */
    private boolean beginTaskSession(int goalMinutes, int attributedMinutes, boolean blockOnFocus) {
        startToken++;
        boolean started = starter.begin(goalMinutes, attributedMinutes, blockOnFocus);
        if (started && machine.hasPlan()) focused.planStarted();
        onTransition();
        return started;
    }

    public boolean pause() {
        boolean paused = starter.pause();
        onTransition();
        return paused;
    }

    public boolean resume() {
        boolean resumed = machine.resume();
        onTransition();
        return resumed;
    }

    /**
     * Stop button ("end early"): drops the whole session (cycles reset) and unbinds
     * {@link FocusTarget}. Not a failure. For a session bound to a task, the whole minutes focused
     * in the current block are kept for that task (rediseño de Proyectos §3.5, decisión d4) and,
     * if the task armed the block mode, the 🚫 goes back to how it was. @return false if there was
     * nothing to cancel.
     */
    public boolean cancelSession() {
        int entryId = FocusTarget.getEntryId();
        long focusedMillis = machine.getCurrentFocusElapsedMillis();
        int pauses = machine.getFocusPauseCount();
        startToken++;
        if (!machine.cancel()) {
            return false;
        }
        repository.recordFocusEndedEarly(entryId, (int) (focusedMillis / MINUTE_MILLIS), pauses);
        // Desvincular: dejar el banner "Focusing: X" colgado sin sesión viva confunde sobre si la
        // siguiente cuenta atrás se atribuiría sola a esa tarea.
        FocusTarget.clear();
        starter.onTaskSessionEnded();
        onTransition();
        return true;
    }

    /** After a failed round: the same round again, from its beginning. */
    public void repeatRound() {
        if (machine.getState() == State.STOPPED) {
            toggle();
        }
    }

    /** After a failed round, or stopped between two: drops the cycle. The rounds done stay recorded. */
    public void endCycle() {
        if (!cancelSession()) {
            resetIdleDisplay();
        }
    }

    /** Skip rest: only in rest states; the cycle still counts. */
    public boolean skipRest() {
        boolean skipped = machine.skipRest();
        onTransition();
        return skipped;
    }

    /**
     * Arms/disarms the 🚫 total-block mode (the caller checks the accessibility grant).
     *
     * @return false, changing nothing, when disarming while it blocks a concentration
     */
    public boolean setBlockModeArmed(boolean armed) {
        if (!starter.setBlockModeArmedByUser(armed)) {
            return false;
        }
        onTransition();
        return true;
    }

    /** The blocked concentration in progress already used its only pause. */
    public boolean isPauseSpent() {
        return starter.isPauseSpent();
    }

    public boolean isBlockModeArmed() {
        return starter.isBlockModeArmed();
    }

    /** Background sound: on/off and which one. It plays only while a concentration runs. */
    public LiveData<FocusSoundController.State> getSoundState() {
        return sound.getState();
    }

    public void toggleSound() {
        sound.toggle();
    }

    /** Choosing a sound also turns it on. */
    public void selectSound(@NonNull FocusSound chosen) {
        sound.select(chosen);
    }

    /** Old fail-alert close -> resetTimer(): show the configured length again when idle. */
    public void resetIdleDisplay() {
        machine.resetIdleDisplay();
        onTransition();
    }

    /**
     * Timer settings popup closed with a changed {@link Configuration} (old
     * {@code checkConfigChanges}). Persisting it is still the caller's job.
     */
    public void onConfigurationChanged(Configuration config) {
        FocusUiState shown = uiState.getValue();
        if (shown != null && shown.isCycleMode() && !config.isHomeIsAutoCycle()) {
            offer.mute(LocalDate.now().toString(), false); // lo acaba de quitar: hoy no se le propone
        }
        machine.onSettingsChanged(toSettings(config));
        onTransition();
    }

    /**
     * Re-pushes the live {@link FocusBlockState} flag. Call from onResume: the accessibility
     * service clears it on (re)connect, so a running armed session must re-assert it.
     */
    public void syncBlockState() {
        if (starter.isBlockModeArmed() && machine.getState() == State.RUNNING
                && accessibilityConsent.isFocusAccepted()) {
            FocusBlockState.setBlocking(appContext,
                    System.currentTimeMillis() + machine.getRemainingMillis(), starter.isPauseSpent());
        } else {
            FocusBlockState.setActive(appContext, false);
        }
    }

    // ===================================================== background grace (FocusBackgroundObserver)

    /**
     * The whole APP went to background (process ON_STOP, u14). Mirrors the old
     * {@code onActivityStopped}: only a running concentration without block mode arms the grace
     * period — with block mode on the accessibility cover already keeps the user from leaving.
     */
    @Override
    public void onAppBackgrounded() {
        if (SystemClock.elapsedRealtime() - roundStartedAt < ROUND_START_RACE_MILLIS
                && machine.getState() == State.RUNNING) {
            giveMinuteToComeBack();
            return;
        }
        if (grace.onBackgrounded(shouldArmGrace())) {
            Log.i(TAG, "App enters background: grace period armed");
        }
    }

    /**
     * Con el 🚫 armado, salir no cuenta como fallo; pero sin el permiso de accesibilidad, o si falta
     * aceptar el texto que cuenta el bloqueo, no se tapa nada y la concentración va como una sin 🚫.
     */
    private boolean shouldArmGrace() {
        return machine.shouldArmBackgroundGrace(starter.isBlockModeArmed()
                && accessibilityConsent.mayArmFocusBlock(appContext));
    }

    /** The app is visible again: disarm a pending grace period. */
    @Override
    public void onAppForegrounded() {
        grace.onForegrounded();
        awayLedger.onFailSeen(); // el aviso de fallo lo enseña esta sesión, que sigue viva
        // B.1: el aviso de fin de fase sólo tiene sentido con la app fuera; al volver, se retira.
        FocusPhaseEndNotifier.cancel(appContext);
    }

    // ============================================================ FocusPhaseAlarm.LiveSession

    /**
     * B.1: sonó la alarma de fin de fase (FocusPhaseEndReceiver, hilo principal). Con la pantalla
     * apagada el tick del Handler va con retraso (uptimeMillis no avanza dormido); la alarma despierta
     * el móvil y la transición ocurre aquí, a su hora. Si el reloj de pared se movió y la fase aún no
     * acabó (o ya no corre), sólo se vuelve a sincronizar la alarma.
     */
    @Override
    public void onPhaseAlarm() {
        if (!machine.isTicking() || !advanceAndNotify()) {
            syncPhaseAlarm();
        }
    }

    @Override
    public void onBreakEndingAlarm() {
        warnBreakEnding();
    }

    @Override
    public void onEndCycleRequested() {
        endCycle();
        grace.cancel();
    }

    private void registerScreenReceiver() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        // EXPORTED: USER_PRESENT lo envía SystemUI, que no es el uid del sistema. Las tres acciones
        // están protegidas: ninguna otra app puede enviarlas.
        ContextCompat.registerReceiver(appContext, screenReceiver, filter,
                ContextCompat.RECEIVER_EXPORTED);
    }

    /** Pantalla encendida y sin pantalla de bloqueo: el usuario puede estar en otra app. */
    private boolean isDeviceInUse() {
        PowerManager power = (PowerManager) appContext.getSystemService(Context.POWER_SERVICE);
        KeyguardManager keyguard =
                (KeyguardManager) appContext.getSystemService(Context.KEYGUARD_SERVICE);
        return (power == null || power.isInteractive())
                && (keyguard == null || !keyguard.isKeyguardLocked());
    }

    private void onGraceExpired() {
        if (machine.fail()) {
            awayLedger.onFailRecorded();
            FocusPhaseEndNotifier.cancel(appContext); // el de volver ya no vale: habla el de fallo
            onTransition();
        } else {
            awayLedger.onGraceStopped(); // la concentración acabó dentro de la gracia
        }
    }

    // ============================================================ FocusTimerStateMachine.Listener

    @Override
    public void onFocusCompleted(long sessionMillis) {
        // Atribuye la sesión a la tarea vinculada (0 = genérica). El auto-completado, si procede,
        // lo evalúa FocusAttributionRepository y avisa por getAutoCompletedTask().
        // v15 (mejora-visual u1): minutos corridos y pausas de esta concentración, de la máquina.
        repository.recordFocusCompleted((int) sessionMillis, FocusTarget.getEntryId(),
                FormatHelper.millisToMinutes((int) machine.getLastFocusElapsedMillis()),
                machine.getFocusPauseCount());
        focused.add(sessionMillis);
        // La máquina cuenta desde el arranque del móvil; si el proceso murió, acabó hace rato, no ahora.
        long ago = Math.max(0L, SystemClock.elapsedRealtime() - machine.getLastFocusEndedAtMillis());
        offer.onFocusCompleted(System.currentTimeMillis() - ago, sessionMillis);
        welcome.focusCompleted();
        focusCompleted.setValue(new SingleEvent<>(sessionMillis));
        if (FocusPhaseAlarm.isAppInForeground()) { // fuera de la app ya suena el aviso
            SoundFeedback.get(appContext).playSuccess();
        }
    }

    @Override
    public void onAllCyclesCompleted(int cycles) {
        starter.onTaskSessionEnded(); // lo aplica el onTransition() que sigue a advance()
        focused.finished(cycles);
        cycleCompleted.setValue(new SingleEvent<>(cycles));
    }

    @Override
    public void onFailed() {
        Log.i(TAG, "Timer failed (background grace expired)");
        repository.recordFail(FocusTarget.getEntryId(),
                FormatHelper.millisToMinutes((int) machine.getLastFocusElapsedMillis()),
                machine.getFocusPauseCount());
        offer.reset();
        FocusUiState failed = buildUiState();
        if (failed.isCycleMode()) {
            focusFailNotifier.fireRound(failed.getCurrentCycle());
        } else {
            focusFailNotifier.fire();
        }
        sessionFailed.setValue(new SingleEvent<>(Boolean.TRUE));
    }

    // =============================================================================== internals

    private void onTick() {
        if (!machine.isTicking()) {
            return;
        }
        if (advanceAndNotify()) {
            return;
        }
        warnPauseEnding();
        warnBreakEnding();
        publish();
        scheduleTick();
    }

    /**
     * Fin de la cuenta atrás en curso, venga del tick o de la alarma (B.1). Con la app fuera publica el
     * aviso de la fase que acaba de terminar: el plan se calcula ANTES de avanzar (es el mismo que
     * llevaba la alarma), y como quien llegue segundo ya no encuentra nada que avanzar, sale una vez.
     *
     * @return true si hubo transición
     */
    private boolean advanceAndNotify() {
        FocusPhaseAlarm.Plan ending = currentPhasePlan();
        boolean resting = machine.getState().isRest();
        if (!machine.advance()) {
            return false;
        }
        boolean roundStarted = resting && machine.getState() == State.RUNNING;
        awayLedger.onGraceStopped(); // la fase acabó a tiempo: haberse ido ya no la hace fallar
        onTransition();
        if (roundStarted) {
            startedRound = ending;
            roundStartedAt = SystemClock.elapsedRealtime();
        }
        if (FocusPhaseAlarm.isAppInForeground()) {
            if (roundStarted) {
                SoundFeedback.get(appContext).playStart(); // nadie ha pulsado play: que se oiga
            }
        } else if (!roundStarted || !giveMinuteToComeBack()) {
            FocusPhaseEndNotifier.post(appContext, ending);
        }
        return true;
    }

    /**
     * La ronda ha empezado sola con el usuario en otra app: tiene un minuto para volver, y se le avisa. Con
     * el móvil bloqueado el minuto espera al desbloqueo; con las apps bloqueadas no hace falta.
     *
     * @return true si el minuto ya corre (y el aviso ha salido)
     */
    private boolean giveMinuteToComeBack() {
        if (!grace.onRoundStartedAway(shouldArmGrace(), FocusSessionConstants.ROUND_START_GRACE_MILLIS)) {
            return false;
        }
        comeBackNotice.run();
        return true;
    }

    private void postRoundNotice(FocusPhaseAlarm.Notice notice) {
        if (grace.isArmed() && !FocusPhaseAlarm.isAppInForeground()) {
            FocusPhaseEndNotifier.postRound(appContext, notice, startedRound, graceDeadlineWall);
        }
    }

    /** Modo ciclos, con la app fuera: avisa una vez cuando al descanso le queda un minuto. */
    private void warnBreakEnding() {
        long left = machine.getRemainingMillis();
        FocusPhaseAlarm.Plan ending = currentPhasePlan();
        if (ending.notice != FocusPhaseAlarm.Notice.ROUND_STARTED
                || machine.getCountdownMillis() <= FocusPhaseAlarm.BREAK_WARNING_MILLIS
                || left > FocusPhaseAlarm.BREAK_WARNING_MILLIS + TICK_MILLIS) {
            breakWarned = false;
        } else if (!breakWarned) {
            breakWarned = true;
            if (!FocusPhaseAlarm.isAppInForeground() && left >= BREAK_WARNING_TOO_LATE_MILLIS) {
                FocusPhaseEndNotifier.postRound(appContext, FocusPhaseAlarm.Notice.BREAK_ENDING, ending,
                        ending.triggerAtWallMillis);
            }
        }
    }

    /** Con la app fuera, avisa una vez cuando a la pausa del modo bloqueo le queda un minuto. */
    private void warnPauseEnding() {
        if (!machine.isPauseLimited()) {
            pauseWarned = false;
        } else if (!pauseWarned && machine.getLimitedPauseRemainingMillis() <= PAUSE_WARNING_MILLIS) {
            pauseWarned = true;
            if (!FocusPhaseAlarm.isAppInForeground()) {
                FocusPhaseEndNotifier.post(appContext, FocusPhaseAlarm.Notice.PAUSE_ENDING, 0);
            }
        }
    }

    /** Next tick right after the displayed second changes (display = floor of remaining). */
    private void scheduleTick() {
        handler.removeCallbacks(tick);
        if (!machine.isTicking()) {
            return;
        }
        long remaining = machine.isPauseLimited()
                ? machine.getLimitedPauseRemainingMillis() : machine.getRemainingMillis();
        long delay = remaining <= 0 ? 0 : (remaining % TICK_MILLIS) + 1;
        handler.postDelayed(tick, Math.min(delay, TICK_MILLIS));
    }

    /** After any transition: persist, push the block flag, publish and (re)arm the ticker. */
    private void onTransition() {
        trackPomodorosInARow();
        focused.settle(machine.getState() == State.STOPPED, machine.getCyclesCompleted(), machine.hasPlan());
        saveState();
        syncBlockState();
        syncRunningFlag();
        syncPhaseAlarm();
        syncForegroundService();
        // Después del servicio: en segundo plano sólo se concede el audio con él en marcha.
        sound.setSession(machine.getState() != State.STOPPED, machine.getState() == State.RUNNING);
        publish();
        publishPresence();
        scheduleTick();
    }

    /** Racha de pomodoros seguidos, y si en este descanso toca proponer el modo ciclos. */
    private void trackPomodorosInARow() {
        State state = machine.getState();
        Settings settings = currentSettings();
        if (state == State.RUNNING && lastState != State.RUNNING && lastState != State.PAUSED) {
            offer.onFocusStarted(System.currentTimeMillis(), settings.restEnabled ? settings.restMillis : 0L);
        }
        lastState = state;
        boolean propose = state.isRest() && !settings.autoCycle
                && (!machine.hasPlan() || machine.planHasNextBlock())
                && offer.shouldOffer(LocalDate.now().toString());
        Integer value = propose ? (Integer) offer.inARow() : null;
        if (!Objects.equals(value, cycleOffer.getValue())) {
            cycleOffer.setValue(value);
        }
    }

    /**
     * F4-u3: cuenta el estado del timer a los amigos (status/ en RTDB). El publicador ignora lo que no
     * cambia, así que se le llama en cada transición; lo transcurrido de la cuenta atrás fija el inicio de
     * una racha restaurada tras la muerte del proceso.
     */
    private void publishPresence() {
        if (!SocialFeature.isAccountEnabled()) {
            return;
        }
        long elapsed = Math.max(0L, machine.getCountdownMillis() - machine.getRemainingMillis());
        presence.get().onTimerState(machine.getState(), elapsed);
    }

    /**
     * B.3: {@link FocusRunningFlag} (lo leen los avisos de amigos y los diarios) dice «concentración
     * corriendo» sólo en RUNNING, con su fin de reloj; cualquier otro estado lo borra.
     */
    private void syncRunningFlag() {
        if (machine.getState() == State.RUNNING) {
            FocusRunningFlag.setRunning(appContext,
                    System.currentTimeMillis() + machine.getRemainingMillis());
        } else {
            FocusRunningFlag.clear(appContext);
        }
    }

    /**
     * B.1: una alarma exacta al fin de la fase que corre, ninguna en cualquier otro estado (pausa,
     * parada, cancelación, saltar descanso, fallo, fin). Con la app a la vista, además, se retira un
     * aviso de fin de fase que siguiera ahí.
     */
    private void syncPhaseAlarm() {
        FocusPhaseAlarm.sync(appContext, currentPhasePlan());
        if (FocusPhaseAlarm.isAppInForeground()) {
            FocusPhaseEndNotifier.cancel(appContext);
        }
    }

    private FocusPhaseAlarm.Plan currentPhasePlan() {
        if (machine.isPauseLimited()) {
            return FocusPhaseAlarm.pausePlan(machine.getLimitedPauseRemainingMillis(),
                    System.currentTimeMillis());
        }
        Settings settings = currentSettings();
        if (machine.hasPlan()) {
            // Plan de una tarea: tras un bloque hay descanso sólo si queda otro bloque, y tras un
            // descanso siempre empieza otro (el siguiente, con su duración). Unos ajustes de un
            // ciclo que lo describen, para que FocusPhaseAlarm.plan siga siendo quien decide el aviso.
            boolean next = machine.planHasNextBlock();
            long nextBlock = machine.getState().isRest()
                    ? planBlockAfterRest() : settings.focusMillis;
            Settings planSettings = new Settings(nextBlock, settings.restMillis,
                    settings.restEnabled && next, 1, machine.getState().isRest() || next,
                    settings.autoCycle);
            return FocusPhaseAlarm.plan(machine.getState(), machine.getRemainingMillis(),
                    System.currentTimeMillis(), planSettings, 0)
                    .withRound(machine.getPlanBlockIndex() + 2, machine.getPlanBlockCount());
        }
        return FocusPhaseAlarm.plan(machine.getState(), machine.getRemainingMillis(),
                System.currentTimeMillis(), settings, machine.getCyclesCompleted());
    }

    /** Durante un descanso del plan: la duración del bloque que lo sigue. */
    private long planBlockAfterRest() {
        long[] blocks = machine.snapshot().planBlocksMillis;
        int next = Math.min(machine.getPlanBlockIndex() + 1, blocks.length - 1);
        return blocks[next];
    }

    /**
     * Arranca {@link HomeForegroundService} cuando empieza una sesión y lo para cuando vuelve a
     * STOPPED (fin de ciclos, cancelación, fallo). Las transiciones a "activa" sólo ocurren por
     * un toque del usuario o al restaurar la Activity, siempre en primer plano; aun así se
     * captura el rechazo del sistema (arranque de FGS desde segundo plano, API 31+).
     */
    private void syncForegroundService() {
        boolean active = machine.getState() != State.STOPPED;
        // B.2: fase + cuenta atrás en la notificación del servicio. Con el servicio ya en marcha se
        // vuelve a publicar el mismo id (nada de startForegroundService desde segundo plano).
        long nowWall = System.currentTimeMillis();
        FocusOngoingNotification.Content content = !active ? null : machine.isPauseLimited()
                ? FocusOngoingNotification.Content.limitedPause(
                        machine.getLimitedPauseRemainingMillis(), nowWall)
                : FocusOngoingNotification.Content.forState(
                        machine.getState(), machine.getRemainingMillis(), nowWall);
        FocusPhaseAlarm.Plan ending = currentPhasePlan();
        FocusOngoingNotification.setLatest(content != null
                && ending.notice == FocusPhaseAlarm.Notice.ROUND_STARTED
                ? content.beforeRound(ending.round, ending.rounds) : content);
        if (active == foregroundServiceOn) {
            if (active) {
                FocusOngoingNotification.repost(appContext);
            }
            return;
        }
        Intent intent = new Intent(appContext, HomeForegroundService.class);
        if (active) {
            try {
                ContextCompat.startForegroundService(appContext, intent);
                foregroundServiceOn = true;
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not start the foreground service", e);
            }
        } else {
            appContext.stopService(intent);
            FocusOngoingNotification.cancel(appContext);
            foregroundServiceOn = false;
        }
    }

    /** El servicio declara reproducción de audio sólo con el sonido activado: se relanza al cambiarlo. */
    private void refreshServiceType() {
        if (!foregroundServiceOn) {
            return;
        }
        try {
            ContextCompat.startForegroundService(appContext,
                    new Intent(appContext, HomeForegroundService.class));
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not refresh the foreground service type", e);
        }
    }

    private void publish() {
        uiState.setValue(buildUiState());
    }

    private FocusUiState buildUiState() {
        Settings settings = currentSettings();
        long remaining = machine.getRemainingMillis();
        long endsAtWall = machine.getState().isRunning()
                ? System.currentTimeMillis() + remaining : 0L;
        boolean plan = machine.hasPlan();
        return new FocusUiState(
                machine.getState(),
                remaining,
                machine.getCountdownMillis(),
                endsAtWall,
                // Plan de una tarea: «x de N» son sus bloques, no los ciclos configurados.
                plan ? machine.getPlanBlockIndex() + 1 : machine.getCurrentCycle(),
                plan ? machine.getPlanBlockCount() : settings.cycles,
                !plan && settings.infiniteCycles,
                machine.getCyclesCompleted(),
                starter.isBlockModeArmed(),
                plan,
                machine.isPauseLimited() ? machine.getLimitedPauseRemainingMillis() : -1L,
                starter.isPauseSpent(),
                settings.autoCycle && settings.restEnabled);
    }

    private void saveState() {
        Snapshot s = machine.snapshot();
        savedState.set(KEY_STATE, s.state.name());
        savedState.set(KEY_REMAINING, s.remainingMillis);
        savedState.set(KEY_ENDS_AT, s.endsAtMillis);
        savedState.set(KEY_COUNTDOWN, s.countdownMillis);
        savedState.set(KEY_SESSION, s.sessionMillis);
        savedState.set(KEY_CYCLES, s.cyclesCompleted);
        savedState.set(KEY_FOCUSED, focused.millis());
        savedState.set(KEY_FOCUS_PAUSES, s.focusPauseCount);
        savedState.set(KEY_LIMITED_PAUSE_END, s.limitedPauseEndsAtMillis);
        savedState.set(KEY_LIMITED_PAUSE_ACTIVE, s.limitedPauseActive);
        savedState.set(KEY_BLOCK_ARMED, starter.isBlockModeArmed());
        savedState.set(KEY_ARMED_BEFORE_TASK, starter.getArmedBeforeTask());
        savedState.set(KEY_PLAN_BLOCKS, s.planBlocksMillis);
        savedState.set(KEY_PLAN_INDEX, s.planBlockIndex);
        savedState.set(KEY_TARGET, s.isLive() ? targetBundle(FocusTarget.toRequest()) : null);
        String owner = savedState.get(KEY_OWNER);
        if (owner == null) {
            owner = UUID.randomUUID().toString();
            savedState.set(KEY_OWNER, owner);
        }
        awayLedger.saveLatest(owner, s, focused.millis(), starter.isBlockModeArmed(),
                starter.getArmedBeforeTask());
    }

    /** La tarea ligada a una sesión viva, para devolverla a FocusTarget tras la muerte del proceso. */
    private static Bundle targetBundle(TaskFocusRequest r) {
        if (r == null) {
            return null;
        }
        Bundle b = new Bundle();
        b.putInt(TARGET_ENTRY, r.getEntryId());
        b.putString(TARGET_TITLE, r.getTitle());
        b.putInt(TARGET_GOAL, r.getGoalMinutes());
        b.putInt(TARGET_ATTRIBUTED, r.getAttributedMinutes());
        b.putBoolean(TARGET_BLOCK, r.isBlockOnFocus());
        b.putInt(TARGET_PROJECT, r.getProjectId());
        b.putString(TARGET_PROJECT_NAME, r.getProjectName());
        b.putString(TARGET_PROJECT_ICON, r.getProjectIconKey());
        b.putInt(TARGET_PROJECT_COLOR, r.getProjectColorIndex());
        return b;
    }

    /** Tras la muerte del proceso FocusTarget está vacío: se le devuelve la tarea de la sesión. */
    private void restoreTarget() {
        Bundle b = savedState.get(KEY_TARGET);
        if (b == null || FocusTarget.isSet() || b.getInt(TARGET_ENTRY) == 0) {
            return;
        }
        FocusTarget.set(new TaskFocusRequest(b.getInt(TARGET_ENTRY), b.getString(TARGET_TITLE),
                b.getInt(TARGET_GOAL), b.getInt(TARGET_ATTRIBUTED), b.getBoolean(TARGET_BLOCK),
                b.getInt(TARGET_PROJECT), b.getString(TARGET_PROJECT_NAME),
                b.getString(TARGET_PROJECT_ICON), b.getInt(TARGET_PROJECT_COLOR)));
        FocusTarget.consumePendingAutoStart(); // la sesión ya existe: nada que arrancar en Home
    }

    private void restoreFromSavedState() {
        // El estado guardado es el de cuando la app pasó a segundo plano; lo que ocurrió después, hasta
        // morir el proceso, sólo está en FocusAwayLedger. Si es de esta sesión, manda.
        FocusAwayLedger.Latest latest = awayLedger.latest(savedState.<String>get(KEY_OWNER));
        Snapshot timer = latest != null ? latest.timer : savedSnapshot();
        Boolean armed = latest != null ? (Boolean) latest.blockArmed
                : savedState.<Boolean>get(KEY_BLOCK_ARMED);
        // u19: sin estado guardado (sesion nueva) arranca como diga "Focus shield" de Screen time.
        starter.restoreBlockModeArmed(
                armed != null ? armed : BlockingSettings.isFocusShieldEnabled(appContext));
        starter.restoreArmedBeforeTask(latest != null
                ? latest.armedBeforeTask : savedState.<Boolean>get(KEY_ARMED_BEFORE_TASK));
        FocusAwayLedger.Abandoned abandoned = awayLedger.takeAbandoned(System.currentTimeMillis());
        boolean unseenFail = awayLedger.takeUnseenFail();
        if (abandoned != null) {
            Log.i(TAG, "The round was abandoned and the process died: recorded as failed");
            repository.recordFail(abandoned.entryId, abandoned.elapsedMinutes, abandoned.pauseCount);
            offer.reset();
            timer = timer == null ? null : timer.asFailed();
        }
        if (abandoned != null || unseenFail) {
            sessionFailed.setValue(new SingleEvent<>(Boolean.TRUE));
        }
        if (timer != null) {
            machine.restore(timer);
            lastState = timer.state;
            focused.restore(latest != null ? latest.focusedMillis : longOr(KEY_FOCUSED, 0L));
            // Antes del advance() de abajo: un bloque que acabó con el proceso muerto se
            // atribuye a su tarea.
            if (timer.isLive()) {
                restoreTarget();
            }
        }
        // A countdown that expired while the process was dead finishes right here (an expired
        // block-mode pause resumes).
        if (machine.isTicking() && machine.advance()) {
            Log.i(TAG, "Restored countdown had already expired: finished on restore");
        }
        onTransition();
    }

    /** El temporizador como quedó en el SavedStateHandle; null si no hay (sesión nueva). */
    @Nullable
    private Snapshot savedSnapshot() {
        String stateName = savedState.get(KEY_STATE);
        if (stateName == null) {
            return null;
        }
        try {
            return new Snapshot(
                    State.valueOf(stateName),
                    longOr(KEY_REMAINING, machine.getRemainingMillis()),
                    longOr(KEY_ENDS_AT, 0L),
                    longOr(KEY_COUNTDOWN, machine.getCountdownMillis()),
                    longOr(KEY_SESSION, machine.getSessionMillis()),
                    intOr(KEY_CYCLES, 0),
                    intOr(KEY_FOCUS_PAUSES, 0),
                    savedState.<long[]>get(KEY_PLAN_BLOCKS),
                    intOr(KEY_PLAN_INDEX, 0),
                    longOr(KEY_LIMITED_PAUSE_END, 0L),
                    Boolean.TRUE.equals(savedState.<Boolean>get(KEY_LIMITED_PAUSE_ACTIVE)));
        } catch (IllegalArgumentException e) {
            Log.e(TAG, "Unknown saved timer state " + stateName, e);
            return null;
        }
    }

    private long longOr(String key, long fallback) {
        Long value = savedState.get(key);
        return value != null ? value : fallback;
    }

    private int intOr(String key, int fallback) {
        Integer value = savedState.get(key);
        return value != null ? value : fallback;
    }

    /**
     * Length of each concentration of the session that has just finished, on average (Cycle complete
     * multiplies it by the cycles done); the configured length when there is none.
     */
    public long getFinishedCycleMillis() {
        return focused.finishedCycle(currentSettings().focusMillis);
    }

    /** The first session after the welcome: its own ending says it all, without the daily celebration. */
    public boolean isFirstSession() {
        return welcome.isFirstSession();
    }

    private Settings currentSettings() {
        return toSettings(configurationManager.getConfiguration());
    }

    private static Settings toSettings(@NonNull Configuration c) {
        return new Settings(c.getHomeTimerTime(), c.getHomeRestTime(), c.isHomeIsRestEnabled(),
                c.getHomeNumberOfCycles(), c.isHomeIsInfiniteCycleEnabled(), c.isHomeIsAutoCycle());
    }

    @Override
    protected void onCleared() {
        backgroundObserver.removeListener(this);
        accessibilityConsent.focusAccepted().removeObserver(consentObserver);
        appContext.unregisterReceiver(screenReceiver);
        // B.1 / B.3: sin timer vivo no hay fin de fase que avisar ni concentración en marcha.
        FocusPhaseAlarm.detach(this);
        FocusPhaseAlarm.sync(appContext, FocusPhaseAlarm.Plan.NONE);
        FocusRunningFlag.clear(appContext);
        FocusOngoingNotification.setLatest(null);
        sound.getState().removeObserver(soundObserver);
        sound.setSession(false, false);
        // The ticker dies with the ViewModel, but leaving the app with back mid-session (activity
        // finishing) still counts as a fail, as before. The process ON_STOP arrives ~700 ms AFTER
        // this (and nobody listens any more), so the grace is armed here with the same rule; one
        // that was already pending is simply left to fire.
        if (!grace.isArmed()) {
            grace.onBackgrounded(shouldArmGrace());
        }
        handler.removeCallbacks(tick);
        if (foregroundServiceOn) {
            appContext.stopService(new Intent(appContext, HomeForegroundService.class));
            FocusOngoingNotification.cancel(appContext);
            foregroundServiceOn = false;
        }
        // Nada podrá volver a apagar el bloqueo total sin un timer vivo (kill-trap): se suelta aquí.
        FocusBlockState.setActive(appContext, false);
        // F4-u3: sin timer vivo los amigos te ven ausente.
        if (SocialFeature.isAccountEnabled()) {
            presence.get().onTimerCleared();
        }
        super.onCleared();
    }
}
