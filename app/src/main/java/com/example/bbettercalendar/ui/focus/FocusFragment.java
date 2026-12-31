package com.example.bbettercalendar.ui.focus;

import android.os.Bundle;
import android.os.SystemClock;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.blocking.AccessibilityDisclosureDialog;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.feedback.SoundFeedback;
import com.example.bbettercalendar.configuration.Configuration;
import com.example.bbettercalendar.configuration.ConfigurationManager;
import com.example.bbettercalendar.database.DbWriteExecutor;
import com.example.bbettercalendar.helpers.FormatHelper;
import com.example.bbettercalendar.popups.FocusPausePopup;
import com.example.bbettercalendar.popups.OnPopupListener;
import com.example.bbettercalendar.popups.PopupHelper;
import com.example.bbettercalendar.popups.TimerPopup;
import com.example.bbettercalendar.social.SocialFeature;
import com.example.bbettercalendar.sound.FocusSound;
import com.example.bbettercalendar.ui.common.SingleEvent;
import com.example.bbettercalendar.ui.common.widget.ProjectAccents;
import com.example.bbettercalendar.ui.home.FocusTarget;
import com.example.bbettercalendar.social.SocialSnapshot;
import com.example.bbettercalendar.social.account.AccountState;
import com.example.bbettercalendar.stats.StreakCalculator;
import com.example.bbettercalendar.ui.common.TopBarHelper;
import com.example.bbettercalendar.ui.common.motion.Motion;
import com.example.bbettercalendar.ui.common.motion.ScreenTransitions;
import com.example.bbettercalendar.ui.common.widget.RingButtonView;
import com.example.bbettercalendar.ui.common.widget.RingState;
import com.example.bbettercalendar.social.account.SocialEntryRouter;
import com.example.bbettercalendar.ui.common.NavOnce;
import com.example.bbettercalendar.ui.social.AvatarPalette;
import com.example.bbettercalendar.ui.social.EntryTarget;
import com.example.bbettercalendar.ui.social.InviteSheet;
import com.example.bbettercalendar.ui.social.SocialEntryNavigator;
import com.example.bbettercalendar.ui.social.SocialEntryViewModel;
import com.example.bbettercalendar.ui.common.widget.AvatarView;
import com.google.android.material.appbar.MaterialToolbar;

import java.util.Date;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Focus screen (u14, {@code navigation_focus}): the running-session UI, «Calm Focus Sanctuary»
 * since 2026-10-14 (.stitch 01b running · 01c rest · 01d paused; only {@code bb_sanct_*} colours).
 *
 * <p>The session itself is the <b>activity-scoped</b> {@link FocusSessionViewModel} shared with
 * Home, so leaving this screen (back arrow, system back) returns to Home <b>without</b> cancelling
 * anything. One-shot outcomes (all cycles done → Cycle complete, fail alert, first pomodoro of the
 * day, auto-completed task) go through {@link FocusSessionEventPresenter}, the same one Home uses.
 * Screen-only data (streak, social mock) comes from the fragment-scoped {@link FocusViewModel}.
 *
 * <p>Controls: stop = {@code cancelSession()} (not a fail); centre = start / pause / resume;
 * skip = {@code skipRest()} only during a rest (the button stays drawn as in the design and
 * explains itself with a toast during a concentration). The 🚫 block-mode toggle is the top-bar
 * action (html 01 trailing {@code do_not_disturb_on}).
 */
@AndroidEntryPoint
public class FocusFragment extends Fragment
        implements AccessibilityDisclosureDialog.OnConsentGrantedListener, OnPopupListener<Object> {

    private static final String TAG = "FocusFragment";
    private static final String DISCLOSURE_TAG = "accessibility_disclosure";
    private static final int FRIEND_COLUMNS = 4;
    private static final float DISABLED_ALPHA = 0.4f;
    private static final float PAUSED_DOT_ALPHA = 0.5f;
    // «Vuelves en 4:32» se lee de un vistazo: es lo que queda al cerrar FocusPausePopup.
    private static final float LIMITED_PAUSE_TEXT_SCALE = 1.25f;

    @javax.inject.Inject
    ConfigurationManager configurationManager;
    @javax.inject.Inject
    com.example.bbettercalendar.blocking.AccessibilityConsent accessibilityConsent;
    @javax.inject.Inject
    @DbWriteExecutor
    java.util.concurrent.ExecutorService dbWriteExecutor;
    // Last "ends at" line painted (the paused one is styled, so compare the raw text).
    @Nullable private String endsAtShown;

    // Same Pomodoro settings sheet Home opens from its cycle chip.
    private final TimerPopup timerPopup = new TimerPopup();

    private FocusSessionViewModel session;
    private FocusViewModel viewModel;
    private FocusSessionEventPresenter sessionEvents;
    // Tarea de Proyectos enfocada (rediseno-proyectos 3.5): chip del proyecto y titulo de la tarea.
    private View projectChipRow;
    private ImageView projectChipIcon;
    private TextView projectChipName;
    private TextView taskTitle;

    @Nullable private MaterialToolbar toolbar;
    private View modeDot;
    private TextView modeChip;
    private View cycleChip;
    private CycleMoonView moon;
    private View statsCard;
    private View stayCard;
    private TextView stayText;
    private FocusRingView ring;
    private TextView timerText;
    private ImageView endsAtIcon;
    private TextView endsAtText;
    private TextView restHint;
    private ImageButton stopButton;
    private RingButtonView playButton;
    /** El botón de Inicio queda justo debajo de este: el segundo toque de un doble toque no pausa lo recién empezado. */
    private static final long PLAY_GUARD_MILLIS = 700L;
    private long viewCreatedAt;
    private ImageButton skipButton;
    private TextView todayText;
    private TextView failsText;
    private TextView streakText;
    private TextView streakWeekText;
    private TextView studyingMeta;
    private LinearLayout friendsGrid;
    @Nullable private SocialSnapshot lastSnapshot;
    @Nullable private SocialEntryViewModel socialEntry;
    private final java.util.List<TextView> timeViews = new java.util.ArrayList<>();
    private String gridSignature = "";
    private boolean ticking;

    // Último estado pintado: los controles sólo se repintan cuando cambia algo más que el tiempo.
    @Nullable private FocusUiState lastRendered;
    // u6: último estado de anillo pintado (null = aún nada en esta vista), para el barrido al empezar.
    @Nullable private RingState lastRingState;
    // Cadenas con el bloqueo activo y la concentración en marcha. chainsShown: lo último pintado en esta
    // vista (null = nada aún: el primer pintado no anima ni suena).
    @Nullable private FocusChains chains;
    @Nullable private Boolean chainsShown;
    @Nullable private FocusSoundPill soundPill;

    public FocusFragment() {
        super(R.layout.fragment_focus);
    }

    // u15: transiciones de pantalla (ScreenTransitions: fundido entre pestañas, eje Z/X, contenedor).
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenTransitions.apply(this);
        ScreenTransitions.focusExpand(this);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        session = new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class);
        viewModel = new ViewModelProvider(this).get(FocusViewModel.class);

        bindViews(view);
        setUpTopBar(view);

        stopButton.setOnClickListener(this::onStopTapped);
        playButton.setOnClickListener(this::onPlayTapped);
        viewCreatedAt = SystemClock.uptimeMillis();
        skipButton.setOnClickListener(this::onSkipTapped);
        // El texto de la pausa limitada vuelve a abrir su pop-up (renderControls lo activa).
        endsAtText.setOnClickListener(v -> showPausePopup());
        endsAtText.setClickable(false);
        // u6: los botones fantasma adoptan la pulsación de la familia (el de anillo ya la trae).
        Motion.pressable(stopButton);
        Motion.pressable(skipButton);

        lastRendered = null;
        lastRingState = null;
        chainsShown = null;
        chains = new FocusChains(view.findViewById(R.id.focusContent), view.findViewById(R.id.focusRingBox),
                view.findViewById(R.id.focusControlsRow), view.findViewById(R.id.focusSoundRow));
        soundPill = new FocusSoundPill(view, new FocusSoundPill.Listener() {
            @Override
            public void onToggleSound() {
                session.toggleSound();
            }

            @Override
            public void onSoundChosen(@NonNull FocusSound sound) {
                session.selectSound(sound);
            }
        });
        session.getSoundState().observe(getViewLifecycleOwner(), soundPill::render);
        session.getUiState().observe(getViewLifecycleOwner(), this::render);
        session.getTodayTimeStudiedMillis().observe(getViewLifecycleOwner(), this::renderToday);
        session.getTodayFails().observe(getViewLifecycleOwner(), this::renderFails);
        viewModel.getStreak().observe(getViewLifecycleOwner(), this::renderStreak);

        // Un solo sitio convierte los resultados de un solo uso en UI (compartido con Home): el
        // primero de los dos que esté visible los consume, así ninguno se pierde.
        sessionEvents = new FocusSessionEventPresenter(this, session, null);
        sessionEvents.observe(getViewLifecycleOwner());

        // D-P12 / d3: una tarea con bloqueo empezo sin el permiso de accesibilidad: la sesion va sin
        // bloqueo y se ensena una vez la explicacion de siempre, con la forma de activarlo.
        session.getBlockUnavailableEvents().observe(getViewLifecycleOwner(), this::onBlockUnavailable);
        accessibilityConsent.focusAccepted().observe(getViewLifecycleOwner(), accepted -> renderBlockAccess());

        // Maqueta social tras FEATURE_SOCIAL_MOCK: con el flag apagado, bloque e invitación GONE.
        View socialBlock = view.findViewById(R.id.focusSocialBlock);
        View invite = view.findViewById(R.id.focusInviteButton);
        SocialFeature.applyVisibility(socialBlock, invite);
        if (SocialFeature.isEnabled()) {
            viewModel.getSocialSnapshot().observe(getViewLifecycleOwner(), this::renderFriends);
        }
        setUpSocialEntry(view, socialBlock, invite);

        SoundFeedback.get(requireContext()); // warm singleton so the first tap is silent-fast
    }

    private void bindViews(@NonNull View view) {
        modeDot = view.findViewById(R.id.focusModeDot);
        modeChip = view.findViewById(R.id.focusModeChip);
        cycleChip = view.findViewById(R.id.focusCycleChip);
        ring = view.findViewById(R.id.focusRing);
        moon = view.findViewById(R.id.focusMoon);
        moon.follow(ring);
        statsCard = view.findViewById(R.id.focusStatsCard);
        stayCard = view.findViewById(R.id.focusStayCard);
        stayText = view.findViewById(R.id.focusStayText);
        // La pantalla entera es donde se expande la tarjeta del temporizador de Home.
        ViewCompat.setTransitionName(view, ScreenTransitions.FOCUS_SCREEN);
        timerText = view.findViewById(R.id.focusTimerText);
        endsAtIcon = view.findViewById(R.id.focusEndsAtIcon);
        endsAtText = view.findViewById(R.id.focusEndsAtText);
        restHint = view.findViewById(R.id.focusRestHint);
        stopButton = view.findViewById(R.id.focusStopButton);
        playButton = view.findViewById(R.id.focusPlayButton);
        skipButton = view.findViewById(R.id.focusSkipButton);
        todayText = view.findViewById(R.id.focusTodayText);
        failsText = view.findViewById(R.id.focusFailsText);
        streakText = view.findViewById(R.id.focusStreakText);
        streakWeekText = view.findViewById(R.id.focusStreakWeekText);
        projectChipRow = view.findViewById(R.id.focusProjectChipRow);
        projectChipIcon = view.findViewById(R.id.focusProjectChipIcon);
        projectChipName = view.findViewById(R.id.focusProjectChip);
        taskTitle = view.findViewById(R.id.focusTaskTitle);
        studyingMeta = view.findViewById(R.id.focusStudyingMeta);
        friendsGrid = view.findViewById(R.id.focusFriendsGrid);
    }

    /**
     * F1-u4: estado «sin cuenta». Con {@link SocialFeature#isAccountEnabled()} y sesión cerrada, el
     * bloque social enseña la llamada a la acción (en lugar de la maqueta) y tocarla sigue
     * SocialEntryRouter. Con sesión, la maqueta de siempre (F4). En release no hace nada.
     */
    private void setUpSocialEntry(@NonNull View view, @NonNull View socialBlock, @NonNull View invite) {
        if (!SocialFeature.isAccountEnabled()) {
            return;
        }
        View header = view.findViewById(R.id.focusStudyingHeader);
        View cta = view.findViewById(R.id.focusNoAccountCta);
        TextView inviteLabel = view.findViewById(R.id.focusInviteLabel);
        SocialEntryViewModel entry = new ViewModelProvider(this).get(SocialEntryViewModel.class);
        socialEntry = entry;
        SocialEntryNavigator.toastFailures(this, entry);
        entry.getEntryStep().observe(getViewLifecycleOwner(), step -> {
            if (step == null) {
                return;
            }
            entry.consumeEntryStep();
            if (step == SocialEntryRouter.Step.DESTINATION && entry.getEntryTarget() == EntryTarget.INVITE) {
                // F2-u8: la hoja Invitar no es un destino del grafo.
                if (getChildFragmentManager().findFragmentByTag(InviteSheet.TAG) == null) {
                    new InviteSheet().show(getChildFragmentManager(), InviteSheet.TAG);
                }
                return;
            }
            SocialEntryNavigator.go(this, step, entry.getEntryTarget());
        });
        View.OnClickListener join = v -> entry.requestEntry();
        entry.getAccountState().observe(getViewLifecycleOwner(), state -> {
            if (state == AccountState.SIGNED_OUT) {
                socialBlock.setVisibility(View.VISIBLE);
                invite.setVisibility(View.VISIBLE);
                header.setVisibility(View.GONE);
                header.setOnClickListener(null);
                friendsGrid.setVisibility(View.GONE);
                cta.setVisibility(View.VISIBLE);
                inviteLabel.setText(R.string.social_cta_button);
                cta.setOnClickListener(join);
                invite.setOnClickListener(join);
            } else {
                header.setVisibility(View.VISIBLE);
                // F2-u7: con sesión, la cabecera del bloque social abre Amigos.
                header.setOnClickListener(v -> entry.requestEntry(EntryTarget.FRIENDS));
                friendsGrid.setVisibility(View.VISIBLE);
                cta.setVisibility(View.GONE);
                cta.setOnClickListener(null);
                inviteLabel.setText(R.string.focus_invite_friends);
                SocialFeature.applyVisibility(socialBlock, invite);
                // F2-u8: con perfil abre la hoja Invitar; con sesión y sin perfil, el router (Crear perfil).
                invite.setOnClickListener(SocialFeature.isEnabled()
                        ? v -> entry.requestEntry(EntryTarget.INVITE)
                        : null);
            }
        });
    }

    /** html 01b: centred "Focus" (20sp semibold), birch back arrow (minimises, never cancels), 🚫 action. */
    private void setUpTopBar(@NonNull View view) {
        toolbar = TopBarHelper.bind(this, view, R.string.title_focus);
        if (toolbar == null) {
            return;
        }
        toolbar.setTitleCentered(true);
        toolbar.getLayoutParams().height =
                getResources().getDimensionPixelSize(R.dimen.focus_sanct_top_bar_height);
        toolbar.setMinimumHeight(toolbar.getLayoutParams().height);
        toolbar.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.bb_sanct_surface));
        toolbar.setTitleTextAppearance(requireContext(), R.style.TextAppearance_BBetter_TopBar_Sanctuary);
        toolbar.setTitleTextColor(ContextCompat.getColor(requireContext(), R.color.bb_sanct_on_surface));
        toolbar.setNavigationIconTint(
                ContextCompat.getColor(requireContext(), R.color.bb_sanct_on_surface));
        toolbar.inflateMenu(R.menu.menu_focus);
        // The round actions must not touch the screen edge.
        keepActionGap();
        // Both actions are action layouts (visible tonal circles): the click goes on the view.
        View settings = actionView(R.id.focusSettingsButton);
        if (settings != null) {
            settings.setOnClickListener(v -> showTimerSettings());
        }
        View block = actionView(R.id.focusBlockModeButton);
        if (block != null) {
            block.setOnClickListener(v -> onBlockModeTapped());
        }
        timerPopup.setOnPopupListener(this);
        renderBlockMode();
    }

    /**
     * InsetsHelper.apply (from TopBarHelper.bind) re-sets the toolbar padding on every insets
     * dispatch from the padding it captured, which wipes a synchronous end padding. So the gap is
     * re-applied from a layout listener, after the insets have been dispatched; the top inset is kept.
     */
    private void keepActionGap() {
        final int gap = getResources().getDimensionPixelSize(R.dimen.focus_action_gap);
        final Runnable reapply = () -> {
            if (toolbar != null && toolbar.getPaddingEnd() != gap) {
                toolbar.setPaddingRelative(toolbar.getPaddingStart(), toolbar.getPaddingTop(),
                        gap, toolbar.getPaddingBottom());
            }
        };
        reapply.run();
        toolbar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> reapply.run());
    }

    @Nullable
    private View actionView(int itemId) {
        if (toolbar == null) {
            return null;
        }
        MenuItem item = toolbar.getMenu().findItem(itemId);
        return item == null ? null : item.getActionView();
    }

    /** Opens the Pomodoro settings sheet (same as Home's cycle chip). */
    private void showTimerSettings() {
        // Guard against a quick double tap: a second show() would throw "Fragment already added".
        if (timerPopup.isAdded() || isStateSaved()
                || getParentFragmentManager().findFragmentByTag("popup_tag") != null) {
            return;
        }
        timerPopup.setConfiguration(configurationManager.getConfiguration());
        timerPopup.show(getParentFragmentManager(), "popup_tag");
    }

    @Override
    public void OnClosePopup(int popupType) {
    }

    @Override
    public void OnClosePopup(int popupType, Object result) {
        if (popupType == PopupHelper.TIMER_POPUP && result instanceof Configuration) {
            Configuration config = (Configuration) result;
            session.onConfigurationChanged(config);
            // Same as Home: persist the (already mutated) configuration off the main thread.
            dbWriteExecutor.execute(() -> configurationManager.updateConfiguration(config));
        }
    }

    // ================================================================== session render

    private void render(@Nullable FocusUiState state) {
        if (state == null || timerText == null) {
            return;
        }
        timerText.setText(FormatHelper.formatTime((int) state.getRemainingMillis(), "mm:ss"));
        renderRings(state);
        renderMoon(state);
        timerText.setTextColor(ContextCompat.getColor(requireContext(), state.isPaused()
                ? R.color.bb_sanct_on_surface_muted : R.color.bb_sanct_on_surface));
        renderEndsAt(state);

        if (!state.controlsDifferFrom(lastRendered)) {
            lastRendered = state;
            return;
        }
        lastRendered = state;
        renderTaskBinding();
        renderChip(state);
        renderStayCard(state);
        renderControls(state);
        renderBlockMode();
        renderChains();
    }

    /**
     * Cadenas de fondo mientras las apps están bloqueadas de verdad: modo bloqueo armado, permiso de
     * accesibilidad concedido y concentración en marcha (no en pausa ni en el descanso). Al cambiar con
     * la pantalla abierta entran desde las esquinas o se retiran, con su sonido; al abrir la pantalla
     * sobre una sesión ya bloqueada aparecen quietas.
     */
    private void renderChains() {
        if (chains == null || lastRendered == null) {
            return;
        }
        if (accessibilityConsent.focusAccepted().getValue() == null) {
            return; // aún sin leer de la base: que no entren con animación en una sesión ya bloqueada
        }
        boolean locked = lastRendered.isBlockingActive() && accessibilityConsent.canFocusBlock(requireContext());
        if (chainsShown != null && chainsShown == locked) {
            return;
        }
        boolean live = chainsShown != null;
        chainsShown = locked;
        chains.setLocked(locked, live, live && locked ? this::popBlockModeIcon : null);
        if (live) {
            SoundFeedback sound = SoundFeedback.get(requireContext());
            if (locked) {
                sound.playChainsLock();
            } else {
                sound.playChainsRelease();
            }
        }
    }

    /** El candado de las cadenas se ha cerrado: el icono de bloqueo de la barra da un pequeño golpe. */
    private void popBlockModeIcon() {
        View icon = actionView(R.id.focusBlockModeButton);
        if (icon == null) {
            return;
        }
        icon.animate().cancel();
        icon.animate().scaleX(1.3f).scaleY(1.3f).setDuration(120)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> icon.animate().scaleX(1f).scaleY(1f).setDuration(230)
                        .setInterpolator(new AccelerateDecelerateInterpolator()).start())
                .start();
    }

    /**
     * html 01b: el arco es lo que QUEDA (se vacía en sentido horario desde arriba). u6: el anillo grande y
     * el del botón salen del mismo {@link RingStateMapper} que Home, así que muestran la misma fracción.
     * Al empezar (reposo → en marcha, o al abrir la pantalla sobre una sesión recién arrancada) el arco
     * se dibuja de 0 a su valor; mientras corre, la luz del centro se mueve como una llama (FocusFlame; solo aquí).
     */
    private void renderRings(@NonNull FocusUiState state) {
        RingStateMapper.Ring r = RingStateMapper.map(state);
        ring.setProgress(r.progress);
        ring.setMode(r.rest ? FocusRingView.Mode.REST : FocusRingView.Mode.FOCUS);
        ring.setPaused(r.state == RingState.PAUSED);
        playButton.setRest(r.rest);
        playButton.setProgress(r.progress);
        boolean firstRender = lastRingState == null;
        // El botón barre él solo en la transición reposo → en marcha; en el primer pintado no sabe.
        playButton.setState(r.state);
        boolean started = firstRender
                ? RingStateMapper.justStarted(state)
                : lastRingState == RingState.IDLE && r.state.ticking();
        if (started) {
            ring.sweepIn();
            if (firstRender) {
                playButton.playStartSweep();
            }
        }
        ring.setBreathing(r.state.ticking());
        lastRingState = r.state;
    }

    /**
     * "CONCENTRATION" / "REST" / "PAUSED" (textAllCaps del appearance Chip), y al lado el chip azul del
     * modo ciclos. Las rondas las cuenta la luna; solo los bloques de una tarea sin el modo van en el texto.
     */
    private void renderChip(@NonNull FocusUiState state) {
        String mode = getString(state.isPaused() ? R.string.home_mode_paused
                : state.isRest() ? R.string.home_mode_rest : R.string.home_mode_concentration);
        // html 01d: en pausa el punto se apaga.
        modeDot.setAlpha(state.isPaused() ? PAUSED_DOT_ALPHA : 1f);
        cycleChip.setVisibility(state.isCycleMode() ? View.VISIBLE : View.GONE);
        modeChip.setText(state.countsRounds() && !state.isCycleMode()
                ? getString(R.string.focus_mode_chip_format, mode,
                        Math.min(state.getCurrentCycle(), state.getTotalCycles()), state.getTotalCycles())
                : mode);
    }

    private void renderMoon(@NonNull FocusUiState state) {
        boolean cycles = state.isCycleMode();
        moon.setVisibility(cycles ? View.VISIBLE : View.GONE);
        if (cycles) {
            moon.show(CycleProgress.of(state), state.isPaused());
        }
    }

    /** Lo que depende del permiso de accesibilidad, que cambia sin que cambie la sesión. */
    private void renderBlockAccess() {
        renderBlockMode();
        renderChains();
        if (lastRendered != null) {
            renderStayCard(lastRendered);
        }
    }

    /** Descanso de un ciclo: la siguiente ronda empieza sola, así que mejor no irse. Hoy/Racha le deja el sitio. */
    private void renderStayCard(@NonNull FocusUiState state) {
        boolean stay = state.isNextRoundAutomatic();
        stayCard.setVisibility(stay ? View.VISIBLE : View.GONE);
        statsCard.setVisibility(stay ? View.GONE : View.VISIBLE);
        if (!stay) {
            return;
        }
        int next = state.getCurrentCycle() + 1;
        String starts = state.getEndsAtMillis() > 0
                ? getString(R.string.focus_stay_starts_at, next, DateFormat.getTimeFormat(requireContext())
                        .format(new Date(state.getEndsAtMillis())))
                : getString(R.string.focus_stay_starts, next);
        boolean blocks = state.isBlockModeArmed() && accessibilityConsent.canFocusBlock(requireContext());
        stayText.setText(getString(R.string.focus_stay_text, starts, getString(blocks
                ? R.string.focus_stay_blocked : R.string.focus_stay_minute)));
    }

    /**
     * Running: "Ends at 17:30" (rest: "Back to focus at 17:35"). Paused: pause glyph + "Paused · the
     * timer is waiting". Idle: "Ready when you are" (no icon).
     */
    private void renderEndsAt(@NonNull FocusUiState state) {
        String line;
        boolean icon;
        if (state.isRunning() && state.getEndsAtMillis() > 0) {
            String at = DateFormat.getTimeFormat(requireContext())
                    .format(new Date(state.getEndsAtMillis()));
            // «Vuelves a concentrarte» solo si la ronda empieza sola; si no, el descanso acaba y espera.
            line = getString(state.isNextRoundAutomatic() ? R.string.focus_back_at : R.string.focus_ends_at,
                    at);
            icon = true;
        } else if (state.isPauseLimited()) {
            // Pausa del modo bloqueo: cuenta atrás hasta que el temporizador sigue solo.
            line = getString(R.string.focus_paused_limited_line,
                    FormatHelper.formatTime((int) state.getLimitedPauseMillis(), "mm:ss"));
            icon = true;
        } else if (state.isPaused()) {
            line = getString(R.string.focus_paused_line);
            icon = true;
        } else {
            line = getString(R.string.focus_idle_line);
            icon = false;
        }
        if (state.isPaused() && line.equals(endsAtShown)
                && endsAtText.getText() instanceof Spannable) {
            icon = false;
        } else if (state.isPaused() && line.indexOf('\n') > 0) {
            // "Paused" (strong) over the hint, centred inside the ring.
            SpannableString sp = new SpannableString(line);
            int nl = line.indexOf('\n');
            sp.setSpan(new StyleSpan(Typeface.BOLD), 0, nl, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            sp.setSpan(new ForegroundColorSpan(
                            ContextCompat.getColor(requireContext(), R.color.bb_sanct_on_surface)),
                    0, nl, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (state.isPauseLimited()) {
                // Crece sólo hasta donde la segunda línea cabe en el anillo (letra grande del sistema).
                float width = endsAtText.getPaint().measureText(line, nl + 1, line.length());
                float fits = (endsAtText.getMaxWidth() - 1) / Math.max(1f, width);
                float scale = Math.max(1f, Math.min(LIMITED_PAUSE_TEXT_SCALE, fits));
                sp.setSpan(new RelativeSizeSpan(scale), 0, line.length(),
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                sp.setSpan(new ForegroundColorSpan(
                                ContextCompat.getColor(requireContext(), R.color.bb_sanct_sage_bright)),
                        nl + 1, line.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            endsAtText.setText(sp);
            icon = false;
        } else if (!line.equals(endsAtShown) || endsAtText.getText() instanceof Spannable) {
            endsAtText.setText(line);
        }
        endsAtShown = line;
        endsAtIcon.setVisibility(icon ? View.VISIBLE : View.GONE);
        endsAtIcon.setImageResource(state.isPaused()
                ? R.drawable.ic_pause_v2_filled_24 : R.drawable.ic_clock_v2_24);
    }

    private void renderControls(@NonNull FocusUiState state) {
        // Centro: play (parado o en pausa) / pausa (corriendo). El icono, el disco y el anillo los pinta
        // RingButtonView desde RingStateMapper (renderRings); aquí solo la descripción.
        boolean running = state.isRunning();
        int playDesc;
        if (running) {
            playDesc = state.isPauseSpent() ? R.string.focus_pause_spent : R.string.focus_pause;
        } else if (state.isPaused()) {
            playDesc = R.string.focus_resume;
        } else {
            playDesc = R.string.focus_start;
        }
        playButton.setContentDescription(getString(playDesc));
        // Pausa del modo bloqueo ya gastada: apagado, pero el toque explica por qué.
        playButton.setAlpha(state.isPauseSpent() ? DISABLED_ALPHA : 1f);
        // html 01c: en descanso el disco del botón pasa a fantasma (RingButtonView, variante focus) y
        // "saltar" se destaca. html 01d: en pausa "saltar" se apaga al 40 %.
        boolean rest = state.isRest();
        skipButton.setBackgroundResource(rest ? R.drawable.bg_sanct_ghost_strong : R.drawable.bg_sanct_ghost);
        skipButton.setAlpha(state.isPaused() ? DISABLED_ALPHA : 1f);
        // La tarjeta «Quédate por aquí» ya dice qué hacer en ese descanso.
        restHint.setVisibility(rest && !state.isNextRoundAutomatic() ? View.VISIBLE : View.GONE);

        endsAtText.setClickable(state.isPauseLimited());

        // Stop: sólo hay algo que parar con una sesión viva o un ciclo a medias.
        boolean active = state.isSessionActive() || state.isCycleWaiting();
        stopButton.setEnabled(active);
        stopButton.setAlpha(active ? 1f : DISABLED_ALPHA);

        // Skip: el diseño lo dibuja siempre; sólo actúa en descanso (como antes en Home).
        skipButton.setContentDescription(getString(state.canSkipRest()
                ? R.string.focus_skip_rest : R.string.focus_skip_rest_unavailable));
    }

    // ================================================================== controls

    private void onPlayTapped(View v) {
        if (SystemClock.uptimeMillis() - viewCreatedAt < PLAY_GUARD_MILLIS) return;
        HapticFeedback.lightTap(v);
        if (session.isPauseSpent()) {
            Toast.makeText(requireContext(), R.string.focus_pause_spent, Toast.LENGTH_SHORT).show();
            return;
        }
        // toggle(): parado → concentración, corriendo → pausa, en pausa → reanudar.
        if (session.toggle()) {
            SoundFeedback.get(requireContext()).playStart();
        } else {
            SoundFeedback.get(requireContext()).playStop();
            showPausePopup();
        }
    }

    /** Pausa del modo bloqueo: el tiempo que queda, en grande. En una pausa libre no hace nada. */
    private void showPausePopup() {
        FocusUiState state = session.getUiState().getValue();
        if (state != null && state.isPauseLimited()) {
            FocusPausePopup.show(getChildFragmentManager());
        }
    }

    private void onStopTapped(View v) {
        HapticFeedback.lightTap(v);
        if (session.cancelSession()) {
            Log.i(TAG, "Session cancelled from Focus");
            SoundFeedback.get(requireContext()).playStop();
        }
    }

    private void onSkipTapped(View v) {
        HapticFeedback.lightTap(v);
        FocusUiState state = session.getUiState().getValue();
        if (state == null || !state.canSkipRest()) {
            Toast.makeText(requireContext(), R.string.focus_skip_rest_unavailable,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (session.skipRest()) {
            SoundFeedback.get(requireContext()).playStop();
        }
    }

    // ================================================================== 🚫 block mode

    /**
     * Off → on needs the accessibility grant and the accepted disclosure: granted → arm now;
     * else the disclosure dialog, and {@link #onAccessibilityConsentGranted()} arms it. On → off
     * never needs a grant, but is refused while it blocks a concentration (or during its limited
     * pause): disarming and pausing would get around the pause limit.
     */
    private void onBlockModeTapped() {
        boolean granted = accessibilityConsent.canFocusBlock(requireContext());
        if (session.isBlockModeArmed() && granted) {
            if (!session.setBlockModeArmed(false)) {
                Toast.makeText(requireContext(), R.string.focus_block_mode_locked,
                        Toast.LENGTH_SHORT).show();
            }
        } else if (!session.isBlockModeArmed() && granted) {
            session.setBlockModeArmed(true);
        } else {
            // Sin el permiso de accesibilidad o sin aceptar el texto (apagado, o armado pero pendiente
            // con la «!»): el diálogo sale al primer toque y el estado no cambia hasta que se acepte.
            accessibilityConsent.focusDialog(requireContext())
                    .show(getChildFragmentManager(), DISCLOSURE_TAG);
        }
        renderBlockMode();
    }

    @Override
    public void onAccessibilityConsentGranted() {
        session.setBlockModeArmed(true);
        renderBlockMode();
    }

    /**
     * Three states, told apart by the glyph itself (no circle behind it): off = muted phone with an
     * open padlock · on = bright phone with a closed red padlock · armed but the accessibility
     * service is not on yet, or its new disclosure is not accepted = greyed phone with a small amber
     * "!" badge.
     */
    private void onBlockUnavailable(@Nullable SingleEvent<Boolean> event) {
        if (event == null || event.isHandled() || !isAdded() || isStateSaved()) {
            return;
        }
        event.consume();
        if (getChildFragmentManager().findFragmentByTag(DISCLOSURE_TAG) == null) {
            accessibilityConsent.focusDialog(requireContext()).show(getChildFragmentManager(), DISCLOSURE_TAG);
        }
    }

    /** Chip del proyecto y titulo cuando la sesion va ligada a una tarea de un proyecto; si no, ocultos. */
    private void renderTaskBinding() {
        if (projectChipRow == null) {
            return;
        }
        boolean titled = FocusTarget.isSet() && FocusTarget.getTitle() != null;
        taskTitle.setVisibility(titled ? View.VISIBLE : View.GONE);
        taskTitle.setText(titled ? FocusTarget.getTitle() : null);
        boolean bound = FocusTarget.isSet() && FocusTarget.getProjectId() > 0;
        projectChipRow.setVisibility(bound ? View.VISIBLE : View.GONE);
        if (!bound) {
            return;
        }
        String name = FocusTarget.getProjectName() == null ? "" : FocusTarget.getProjectName();
        projectChipName.setText(name);
        projectChipRow.setContentDescription(getString(R.string.focus_project_chip_desc, name));
        projectChipIcon.setImageResource(ProjectAccents.projectIconRes(FocusTarget.getProjectIconKey()));
        projectChipIcon.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(),
                        ProjectAccents.colorResFor(FocusTarget.getProjectColorIndex()))));
    }

    private void renderBlockMode() {
        if (toolbar == null || session == null) {
            return;
        }
        MenuItem item = toolbar.getMenu().findItem(R.id.focusBlockModeButton);
        View view = item == null ? null : item.getActionView();
        if (!(view instanceof ImageView)) {
            return;
        }
        @DrawableRes int glyph;
        int title;
        int desc;
        if (!session.isBlockModeArmed()) {
            glyph = R.drawable.ic_focus_block_off_24;
            title = R.string.home_block_mode_off;
            desc = R.string.focus_block_mode_desc_off;
        } else if (accessibilityConsent.canFocusBlock(requireContext())) {
            glyph = R.drawable.ic_focus_block_on_24;
            title = R.string.home_block_mode_on;
            desc = R.string.focus_block_mode_desc_on;
        } else if (accessibilityConsent.isFocusRenewalPending(requireContext())) {
            glyph = R.drawable.ic_focus_block_pending_24;
            title = R.string.focus_block_mode_not_accepted;
            desc = R.string.focus_block_mode_desc_not_accepted;
        } else {
            glyph = R.drawable.ic_focus_block_pending_24;
            title = R.string.home_block_mode_pending;
            desc = R.string.focus_block_mode_desc_pending;
        }
        ImageView icon = (ImageView) view;
        icon.setBackgroundResource(R.drawable.bg_sanct_action_plain);
        icon.setImageTintList(null);
        icon.setImageResource(glyph);
        icon.setContentDescription(getString(title) + ". " + getString(desc));
        item.setTitle(title);
    }

    // ================================================================== today / streak

    private void renderToday(@Nullable Integer millis) {
        if (todayText == null) {
            return;
        }
        todayText.setText(FormatHelper.formatDuration(millis == null ? 0 : millis));
    }

    private void renderFails(@Nullable Integer fails) {
        if (failsText == null) {
            return;
        }
        int n = fails == null ? 0 : fails;
        failsText.setText(getResources().getQuantityString(R.plurals.focus_fails_today, n, n));
        // html 01b has no fails line: it only shows up once there is a missed session today.
        failsText.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
    }

    private void renderStreak(@Nullable StreakCalculator.Result streak) {
        if (streakText == null) {
            return;
        }
        // Racha semanal (plan racha-semanal-y-constancia): semanas seguidas + días de esta semana.
        int weeks = streak == null ? 0 : streak.weekStreak;
        streakText.setText(getResources().getQuantityString(R.plurals.streak_weeks, weeks, weeks));
        if (streakWeekText != null) {
            streakWeekText.setVisibility(streak == null ? View.GONE : View.VISIBLE);
            if (streak != null) {
                streakWeekText.setText(getString(R.string.streak_this_week,
                        streak.daysThisWeek, streak.goal));
            }
        }
    }

    // ================================================================== studying now (F4-u5)

    private void renderFriends(@Nullable SocialSnapshot snapshot) {
        if (friendsGrid == null || snapshot == null) {
            return;
        }
        lastSnapshot = snapshot;
        FocusFriendsUi.Result ui = FocusFriendsUi.map(snapshot, System.currentTimeMillis());
        studyingMeta.setText(ui.header);
        buildGrid(ui);
        scheduleTick();
    }

    private void buildGrid(@NonNull FocusFriendsUi.Result ui) {
        friendsGrid.removeAllViews();
        timeViews.clear();
        gridSignature = signatureOf(ui);
        if (ui.empty) {
            // Sin amigos: estado vacio que lleva a Invitar (nunca nombres inventados).
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.focus_friends_empty);
            empty.setTextAppearance(R.style.TextAppearance_BBetter_Caption);
            empty.setTextColor(ContextCompat.getColor(requireContext(), R.color.bb_sanct_on_surface_muted));
            empty.setOnClickListener(v -> {
                if (socialEntry != null) {
                    socialEntry.requestEntry(EntryTarget.INVITE);
                }
            });
            friendsGrid.addView(empty, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            return;
        }
        int rowGap = getResources().getDimensionPixelSize(R.dimen.focus_sanct_friend_row_gap);
        int colGap = getResources().getDimensionPixelSize(R.dimen.focus_friend_col_gap);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        LinearLayout row = null;
        int shown = ui.cells.size();
        for (int i = 0; i < shown; i++) {
            if (i % FRIEND_COLUMNS == 0) {
                row = new LinearLayout(requireContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setBaselineAligned(false);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                rowLp.topMargin = i == 0 ? 0 : rowGap;
                friendsGrid.addView(row, rowLp);
            }
            View cell = inflater.inflate(R.layout.item_focus_friend, row, false);
            bindFriend(cell, ui.cells.get(i));
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) cell.getLayoutParams();
            lp.setMarginStart(i % FRIEND_COLUMNS == 0 ? 0 : colGap);
            row.addView(cell, lp);
        }
        // Completa la ultima fila con huecos para que las columnas no se ensanchen.
        if (row != null) {
            for (int i = shown % FRIEND_COLUMNS; i != 0 && i < FRIEND_COLUMNS; i++) {
                View filler = new View(requireContext());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMarginStart(colGap);
                row.addView(filler, lp);
            }
        }
    }

    private void bindFriend(@NonNull View cell, @NonNull FocusFriendsUi.Cell c) {
        AvatarView avatar = cell.findViewById(R.id.focusFriendAvatar);
        TextView name = cell.findViewById(R.id.focusFriendName);
        TextView time = cell.findViewById(R.id.focusFriendTime);
        avatar.setName(c.name);
        avatar.setInitials(c.initials);
        avatar.setFillColor(AvatarPalette.color(requireContext(), c.avatarColor));
        avatar.setInitialsColor(AvatarPalette.onColor(requireContext()));
        avatar.setBadgeIcon(c.crown ? R.drawable.ic_crown_24 : 0);
        name.setText(c.name);
        // F5-u8 (d3): tocar a un amigo abre su perfil (alli van el animo y el empujon).
        cell.setOnClickListener(v -> openFriendProfile(c));
        timeViews.add(c.line == FocusFriendsUi.Line.TIME ? time : null);
        cell.setAlpha(c.alpha);
        switch (c.line) {
            case TIME:
                avatar.setStatus(AvatarView.Status.STUDYING);
                time.setText(c.timeText);
                break;
            case PAUSED:
                avatar.setStatus(AvatarView.Status.STUDYING);
                time.setTextColor(ContextCompat.getColor(requireContext(), R.color.bb_sanct_on_surface_muted));
                time.setText(R.string.focus_friend_paused);
                break;
            default:
                // html 01: la CELDA entera al 40 % (avatar, nombre y "away"); AvatarView ya se pone a
                // 0,4 en AWAY, asi que el avatar vuelve a 1 para no quedar al 16 %.
                avatar.setStatus(AvatarView.Status.AWAY);
                avatar.setAlpha(1f);
                name.setTextColor(ContextCompat.getColor(requireContext(), R.color.bb_sanct_on_surface_muted));
                time.setTextColor(ContextCompat.getColor(requireContext(), R.color.bb_sanct_on_surface_muted));
                time.setText(R.string.focus_friend_away);
                break;
        }
    }

    private void openFriendProfile(@NonNull FocusFriendsUi.Cell c) {
        Bundle args = new Bundle();
        args.putString("uid", c.uid);
        args.putString("handle", c.handle);
        args.putString("name", c.name);
        args.putInt("color", c.avatarColor);
        NavOnce.to(NavHostFragment.findNavController(this), R.id.navigation_friend_profile, args);
    }

    @NonNull
    private static String signatureOf(@NonNull FocusFriendsUi.Result ui) {
        StringBuilder sb = new StringBuilder();
        for (FocusFriendsUi.Cell c : ui.cells) {
            sb.append(c.uid).append('|').append(c.line).append('|').append(c.crown).append(';');
        }
        return sb.toString();
    }

    // Tiempo en vivo: una vez por segundo mientras la pantalla es visible (onResume..onPause).
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            ticking = false;
            if (friendsGrid == null || lastSnapshot == null || !isResumed()) {
                return;
            }
            FocusFriendsUi.Result ui = FocusFriendsUi.map(lastSnapshot, System.currentTimeMillis());
            if (!signatureOf(ui).equals(gridSignature)) {
                buildGrid(ui);
            } else {
                for (int i = 0; i < timeViews.size() && i < ui.cells.size(); i++) {
                    TextView t = timeViews.get(i);
                    if (t != null) {
                        t.setText(ui.cells.get(i).timeText);
                    }
                }
            }
            scheduleTick();
        }
    };

    private void scheduleTick() {
        if (friendsGrid == null || ticking || !isResumed() || lastSnapshot == null
                || lastSnapshot.getStudyingCount() == 0) {
            return;
        }
        ticking = true;
        friendsGrid.postDelayed(tick, 1000L);
    }

    private void stopTick() {
        ticking = false;
        if (friendsGrid != null) {
            friendsGrid.removeCallbacks(tick);
        }
    }

    // ================================================================== lifecycle

    @Override
    public void onResume() {
        super.onResume();
        // The accessibility service clears the live block flag when it reconnects, and there is no
        // callback from Settings: re-assert the flag and re-render the 🚫 state.
        session.syncBlockState();
        // También al volver de Ajustes con el permiso de accesibilidad recién concedido.
        renderBlockAccess();
        // Red de seguridad: un resultado que llegó con el estado guardado sigue pendiente.
        sessionEvents.recheck();
        onBlockUnavailable(session.getBlockUnavailableEvents().getValue());
        // Con una sesión en marcha no se interrumpe.
        FocusUiState current = session.getUiState().getValue();
        if (current == null || !current.isSessionActive()) {
            accessibilityConsent.renewIfOutdated(this, DISCLOSURE_TAG);
        }
        scheduleTick();
    }

    @Override
    public void onPause() {
        stopTick();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        stopTick();
        lastSnapshot = null;
        socialEntry = null;
        timeViews.clear();
        lastRendered = null;
        lastRingState = null;
        endsAtShown = null;
        if (chains != null) {
            chains.release();
            chains = null;
        }
        chainsShown = null;
        if (soundPill != null) {
            soundPill.release();
            soundPill = null;
        }
        toolbar = null;
        modeDot = null;
        modeChip = null;
        cycleChip = null;
        if (moon != null) {
            moon.follow(null);
        }
        moon = null;
        statsCard = null;
        stayCard = null;
        stayText = null;
        ring = null;
        timerText = null;
        endsAtIcon = null;
        endsAtText = null;
        restHint = null;
        stopButton = null;
        playButton = null;
        skipButton = null;
        todayText = null;
        failsText = null;
        streakText = null;
        streakWeekText = null;
        studyingMeta = null;
        friendsGrid = null;
        super.onDestroyView();
    }
}
