package com.example.bbettercalendar.ui.home;

import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.FragmentNavigator;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.PomodoroLock;
import com.example.bbettercalendar.configuration.Configuration;
import com.example.bbettercalendar.configuration.ConfigurationManager;
import com.example.bbettercalendar.databinding.FragmentHomeBinding;
import com.example.bbettercalendar.feedback.HapticFeedback;
import com.example.bbettercalendar.feedback.SoundFeedback;
import com.example.bbettercalendar.helpers.FormatHelper;
import com.example.bbettercalendar.popups.FocusPausePopup;
import com.example.bbettercalendar.popups.OnPopupListener;
import com.example.bbettercalendar.popups.PopupHelper;
import com.example.bbettercalendar.popups.TimerPopup;
import com.example.bbettercalendar.social.Friend;
import com.example.bbettercalendar.social.SocialFeature;
import com.example.bbettercalendar.social.SocialSnapshot;
import com.example.bbettercalendar.social.account.AccountState;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.ui.common.NavOnce;
import com.example.bbettercalendar.ui.common.motion.Motion;
import com.example.bbettercalendar.ui.common.motion.ScreenTransitions;
import com.example.bbettercalendar.ui.common.widget.AvatarView;
import com.example.bbettercalendar.ui.common.widget.RowDividers;
import com.example.bbettercalendar.ui.common.widget.TabularDigitsSpan;
import com.example.bbettercalendar.ui.focus.FocusSessionEventPresenter;
import com.example.bbettercalendar.ui.focus.FocusSessionViewModel;
import com.example.bbettercalendar.ui.focus.FocusSwitchDialog;
import com.example.bbettercalendar.ui.focus.FocusUiState;
import com.example.bbettercalendar.ui.focus.TaskFocusRequest;
import com.example.bbettercalendar.ui.social.AvatarPalette;
import com.example.bbettercalendar.ui.social.StudyingSummary;
import com.example.bbettercalendar.ui.social.EntryTarget;
import com.example.bbettercalendar.ui.social.SocialEntryNavigator;
import com.example.bbettercalendar.ui.social.SocialEntryViewModel;
import com.example.bbettercalendar.ui.welcome.FirstStepsCard;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.snackbar.Snackbar;

import java.util.Collections;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Inicio (rediseño, entrega 1). Sólo muestra y arranca: la sesión de pomodoro vive en
 * {@link FocusSessionViewModel} (ámbito de actividad) y su UI en marcha es la pantalla Focus
 * ({@code navigation_focus}). El bloque principal enseña la siguiente tarea y su botón empieza esa
 * ({@link HomeHero}); con una sesión viva, vuelve a Focus con lo que queda y se puede pausar. Stop, saltar
 * descanso, modo bloqueo y fallos de hoy viven en Focus (u14).
 */
@AndroidEntryPoint
public class HomeFragment extends Fragment
        implements View.OnClickListener, OnPopupListener<Object>, InsetsHelper.OwnsTopInset {

    private final String TAG = "HomeFragmentTag";
    /** Lo que se puede deshacer un «Quitar». Encima de las pestañas: un toque tarde no cambia de pantalla. */
    private static final int UNDO_MILLIS = 6000;
    private static final int MAX_FRIEND_AVATARS = 3;

    private FragmentHomeBinding binding;
    HomeViewModel homeViewModel;
    // El pomodoro (máquina de estados, ticker, gracia por segundo plano, guardado, servicio en
    // primer plano) vive en este ViewModel de ÁMBITO DE ACTIVIDAD (u2/u13): Home observa y delega.
    private FocusSessionViewModel focusSession;
    private final TimerPopup timerPopup = new TimerPopup();
    private FocusSessionEventPresenter sessionEvents;
    private FirstStepsCard firstSteps;
    // Solo con SocialFeature.isAccountEnabled(); lo comparten el avatar y el diálogo del nombre.
    @Nullable private SocialEntryViewModel socialEntry;
    // El aviso con «Deshacer» de la última «Quitar».
    @Nullable private Snackbar undoBar;
    private boolean sessionWasActive;

    // "Today" task list (spec tasks-home-today)
    private TodayTaskAdapter todayTaskAdapter;
    private TodayTaskAdapter overdueTaskAdapter;
    private boolean overdueExpanded = false;
    private List<CalendarEntry> todayTasks = Collections.emptyList();
    private List<CalendarEntry> overdueTasks = Collections.emptyList();
    // u6: hasta la primera emisión de tareas se enseña el esqueleto.
    private boolean tasksLoaded;

    @Inject
    ConfigurationManager configurationManager;

    // u15: transiciones de pantalla (ScreenTransitions: fundido entre pestañas, eje Z/X, contenedor).
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenTransitions.apply(this);
    }

    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        homeViewModel = new ViewModelProvider(this).get(HomeViewModel.class);
        focusSession = new ViewModelProvider(requireActivity()).get(FocusSessionViewModel.class);

        binding = FragmentHomeBinding.inflate(inflater, container, false);

        binding.homePlayButton.setOnClickListener(this);
        // El botón crece hasta ser la pantalla Focus.
        ViewCompat.setTransitionName(binding.homePlayButton, ScreenTransitions.FOCUS_SCREEN);
        binding.homePauseButton.setOnClickListener(this);
        binding.homeCycleChip.setOnClickListener(this);
        binding.homeBellButton.setOnClickListener(this);
        binding.homeNextUpCard.setOnClickListener(this);
        // El dibujo va bajo la barra de estado; la cabecera, debajo de ella.
        InsetsHelper.apply(binding.homeHeader, InsetsHelper.TOP);
        InsetsHelper.apply(binding.homeStatusVeil, InsetsHelper.TOP);
        binding.homeScroll.setOnScrollChangeListener(
                (View.OnScrollChangeListener) (v, x, y, oldX, oldY) -> onScrolled(y));
        // Al volver con el sitio guardado el scroll se restaura sin avisar.
        binding.homeScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> onScrolled(v.getScrollY()));

        timerPopup.setOnPopupListener(this);

        // Header (F1-u8): saludo e iniciales salen del perfil, del nombre local o, sin nada, un
        // saludo genérico (GreetingResolver). Tocar el avatar abre Mi perfil o el nombre local.
        homeViewModel.getGreeting().observe(getViewLifecycleOwner(), this::renderGreeting);
        binding.homeAvatar.setContentDescription(getString(R.string.local_name_avatar_cd));
        binding.homeAvatar.setOnClickListener(v -> onAvatarClicked());

        // Bloque principal: sale del estado de la sesión y de las tareas.
        focusSession.getUiState().observe(getViewLifecycleOwner(), state -> {
            renderRunningTask(state);
            renderHero();
            boolean active = state != null && state.isSessionActive();
            // Su tarea pudo marcarse a mitad: con el temporizador ya parado, deja de proponerse.
            if (sessionWasActive && !active) releaseGoneTarget();
            sessionWasActive = active;
        });
        homeViewModel.getEverFocused().observe(getViewLifecycleOwner(), ever -> renderHero());
        // Resultados de un solo uso de la sesión (ciclos completados → Cycle complete, fallo,
        // primer pomodoro del día, tarea auto-completada): los pinta el presentador compartido con
        // Focus (u14); el primero de los dos que esté visible los consume.
        sessionEvents = new FocusSessionEventPresenter(this, focusSession, this::renderHero);
        sessionEvents.observe(getViewLifecycleOwner());

        firstSteps = new FirstStepsCard(this, binding.homeFirstSteps.getRoot(), this::renderFriendsRow);

        // Amigos estudiando (GONE sin hueco con las cuentas apagadas).
        SocialFeature.applyVisibility(binding.homeFriendsCard);
        if (SocialFeature.isEnabled()) {
            homeViewModel.getSocialSnapshot().observe(getViewLifecycleOwner(), this::renderFriends);
        }
        setUpSocialEntry();
        // F2-u8: el punto de la campana, solo con avisos sin leer o solicitudes.
        homeViewModel.getBellRequests().observe(getViewLifecycleOwner(), requests -> {
            if (binding == null) {
                return;
            }
            binding.homeBellDot.setVisibility(requests != null && requests > 0 ? View.VISIBLE : View.GONE);
        });

        homeViewModel.getNextUp().observe(getViewLifecycleOwner(), this::renderNextUp);

        setUpTaskList();

        // u6: entrada escalonada de las tarjetas, solo la primera vez (no al volver de Focus).
        if (homeViewModel.consumeEntrance()) {
            Motion.staggerIn(binding.homeContent);
        }

        // Sin restauración manual: la sesión sobrevive a la rotación en el ViewModel de actividad
        // y a la muerte del proceso en su SavedStateHandle (instante de fin, no ticks).
        return binding.getRoot();
    }

    /**
     * «Hoy» (spec tasks-home-today): las tareas de hoy con su casilla, «Añadir» (hoja) y, debajo, la atrasada
     * más antigua, con las demás plegadas en «y 3 más».
     */
    private void setUpTaskList() {
        // u6: la fila y la cuenta de hechas cambian al instante; el guardado llega después.
        todayTaskAdapter = new TodayTaskAdapter(false, (entry, done) -> {
            onTaskMarked(entry, done);
            renderTasksTitle();
        });
        todayTaskAdapter.setOnTaskChosenListener(this::onTaskChosen);
        todayTaskAdapter.setOnTaskLockedListener(this::onLockedTaskTapped);
        // Las atrasadas pasan un removeListener: habilita «Quitar», que retira (sin borrar) la
        // serie/tarea atrasada — datos conservados para stats (spec tasks-recurrence).
        overdueTaskAdapter = new TodayTaskAdapter(true, this::onTaskMarked, this::onRemoveOverdue);
        overdueTaskAdapter.setOnTaskChosenListener(this::onTaskChosen);
        overdueTaskAdapter.setOnTaskLockedListener(this::onLockedTaskTapped);
        tasksLoaded = false;
        binding.homeTasksSkeleton.show();

        binding.homeTodayTaskList.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.homeTodayTaskList.setAdapter(todayTaskAdapter);
        binding.homeOverdueTaskList.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.homeOverdueTaskList.setAdapter(overdueTaskAdapter);
        binding.homeTodayTaskList.addItemDecoration(new RowDividers(binding.homeTodayTaskList, false));
        binding.homeOverdueTaskList.addItemDecoration(new RowDividers(binding.homeOverdueTaskList, true));
        // u6: las filas se mueven (DiffUtil) pero no se funden al cambiar.
        disableChangeFade(binding.homeTodayTaskList);
        disableChangeFade(binding.homeOverdueTaskList);

        binding.homeAddTaskButton.setOnClickListener(this);
        binding.homeShowOverdueButton.setOnClickListener(this);

        homeViewModel.getTodayTasks().observe(getViewLifecycleOwner(), tasks -> {
            boolean first = !tasksLoaded;
            tasksLoaded = true;
            if (first) {
                binding.homeTasksSkeleton.hide();
            }
            todayTasks = tasks == null ? Collections.emptyList() : tasks;
            todayTaskAdapter.submitList(tasks);
            boolean empty = todayTasks.isEmpty();
            binding.homeTasksEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.homeTodayTaskList.setVisibility(empty ? View.GONE : View.VISIBLE);
            renderTasksTitle();
            renderHero();
        });
        homeViewModel.getOverdueTasks().observe(getViewLifecycleOwner(), tasks -> {
            overdueTasks = tasks;
            renderOverdue();
            renderHero();
        });
        homeViewModel.getProjects().observe(getViewLifecycleOwner(), projects -> {
            todayTaskAdapter.setProjects(projects);
            overdueTaskAdapter.setProjects(projects);
        });
    }

    private static void disableChangeFade(@NonNull RecyclerView list) {
        if (list.getItemAnimator() instanceof SimpleItemAnimator) {
            ((SimpleItemAnimator) list.getItemAnimator()).setSupportsChangeAnimations(false);
        }
    }

    /** «Hoy» o «Hoy, 3 hechas», con lo que se ve ahora (incluye lo recién marcado). */
    private void renderTasksTitle() {
        if (binding == null || todayTaskAdapter == null) {
            return;
        }
        int done = todayTaskAdapter.countDoneNow();
        binding.homeTasksTitle.setText(done == 0 ? getString(R.string.home_tasks_today)
                : getResources().getQuantityString(R.plurals.home_today_done, done, done));
    }

    private void openQuickAdd() {
        // childFragmentManager: QuickAddTaskSheet localiza este fragment como parent
        // para compartir el HomeViewModel.
        if (getChildFragmentManager().findFragmentByTag(QuickAddTaskSheet.SHEET_TAG) == null) {
            new QuickAddTaskSheet().show(getChildFragmentManager(), QuickAddTaskSheet.SHEET_TAG);
        }
    }

    /** La atrasada más antigua y, desplegadas, todas; la que está en marcha se ve siempre. */
    private void renderOverdue() {
        int total = overdueTasks.size();
        overdueTaskAdapter.submitList(overdueExpanded || total < 2 ? overdueTasks
                : RunningTask.first(overdueTasks, FocusTarget.getEntryId()).subList(0, 1));
        binding.homeOverdueTaskList.setVisibility(total == 0 ? View.GONE : View.VISIBLE);
        binding.homeShowOverdueButton.setVisibility(total < 2 ? View.GONE : View.VISIBLE);
        if (total < 2) return;
        binding.homeShowOverdueButton.setText(overdueExpanded ? getString(R.string.home_overdue_less)
                : getResources().getQuantityString(R.plurals.home_overdue_more, total - 1, total - 1));
        binding.homeShowOverdueButton.setIconResource(
                overdueExpanded ? R.drawable.ic_expand_less_24 : R.drawable.ic_expand_more_24);
    }

    private void onTaskMarked(CalendarEntry entry, boolean done) {
        homeViewModel.setTaskDoneSoon(entry, done);
        if (done) releaseTarget(entry.getId());
        renderHero();
    }

    /** El temporizador parado que era de esta tarea queda libre: el botón ya no la ofrece. */
    private void releaseTarget(int entryId) {
        FocusUiState state = focusSession.getUiState().getValue();
        if (state == null || state.isSessionActive() || FocusTarget.getEntryId() != entryId) return;
        // Los bloques que quedaran eran de esa tarea: se van con ella.
        if (state.isTaskPlan()) focusSession.endCycle();
        else FocusTarget.clear();
    }

    private void onRemoveOverdue(CalendarEntry entry) {
        if (binding == null) return;
        releaseTarget(entry.getId());
        homeViewModel.removeOverdue(entry);
        undoBar = Snackbar.make(binding.getRoot(), R.string.home_overdue_removed, UNDO_MILLIS)
                .setAnchorView(requireActivity().findViewById(R.id.nav_view))
                .setAction(R.string.projects_main_undo, v -> homeViewModel.undoRemoval())
                .addCallback(new Snackbar.Callback() {
                    @Override
                    public void onDismissed(Snackbar bar, int event) {
                        // También si lo tapa otro aviso; tras otra «Quitar» esta ya se confirmó al empezar.
                        if (event != DISMISS_EVENT_ACTION) homeViewModel.confirmRemoval(entry);
                    }
                });
        undoBar.show();
    }

    /** Al subir, la cabecera se apaga antes de llegar a la barra de estado y el velo entra con el texto. */
    private void onScrolled(int y) {
        if (binding == null) return;
        float fade = getResources().getDimension(R.dimen.home_header_fade);
        binding.homeHeader.setAlpha(Math.max(0f, 1f - y / fade));
        int status = binding.homeStatusVeil.getHeight();
        float left = binding.homeBlockTop.getHeight() - status - y;
        binding.homeStatusVeil.setAlpha(Math.max(0f, Math.min(1f, 1f - left / fade)));
    }

    // ------------------------------------------------------------------ bloque principal

    @NonNull
    private HomeHero hero(@NonNull FocusUiState state) {
        return HomeHero.of(state, homeViewModel.getChosenTaskId(), FocusTarget.getEntryId(), todayTasks, overdueTasks);
    }

    /** Llega en cada tick: solo se toca lo que cambia. */
    private void renderHero() {
        FocusUiState state = focusSession.getUiState().getValue();
        if (binding == null || state == null) return;
        HomeHero hero = hero(state);
        boolean live = hero.kind == HomeHero.Kind.LIVE;
        // Hasta la primera emisión de tareas no se sabe cuál es la siguiente.
        boolean known = live || tasksLoaded;
        binding.homeHeroLine.setVisibility(known ? View.VISIBLE : View.INVISIBLE);
        binding.homeHeroTitle.setVisibility(known ? View.VISIBLE : View.INVISIBLE);
        boolean firstSession = hero.kind == HomeHero.Kind.FREE
                && Boolean.FALSE.equals(homeViewModel.getEverFocused().getValue());
        put(binding.homeHeroLine, heroLine(hero, state));
        put(binding.homeHeroTitle, heroTitle(hero, firstSession));

        put(binding.homePlayButton, live ? backToFocus(state)
                : getString(R.string.home_start_minutes, heroMinutes(hero, state)));
        // Con la cuenta atrás en el texto, TalkBack leería el botón distinto cada segundo.
        binding.homePlayButton.setContentDescription(live ? getString(R.string.home_open_focus) : null);
        int icon = live || firstSession ? 0 : R.drawable.ic_play_v2_filled_24;
        if (!Integer.valueOf(icon).equals(binding.homePlayButton.getTag())) {
            binding.homePlayButton.setTag(icon);
            binding.homePlayButton.setIconResource(icon);
        }

        binding.homeCycleChip.setVisibility(live ? View.GONE : View.VISIBLE);
        binding.homePauseButton.setVisibility(live ? View.VISIBLE : View.GONE);
        if (live) renderPause(state);
    }

    private void renderPause(@NonNull FocusUiState state) {
        int text = state.isRunning() ? R.string.home_pause
                : state.isPaused() ? R.string.home_resume : R.string.home_start_rest;
        if (Integer.valueOf(text).equals(binding.homePauseButton.getTag())) return;
        binding.homePauseButton.setTag(text);
        binding.homePauseButton.setText(text);
        binding.homePauseButton.setIconResource(
                state.isRunning() ? R.drawable.ic_pause_v2_filled_24 : R.drawable.ic_play_v2_filled_24);
    }

    @NonNull
    private String heroLine(@NonNull HomeHero hero, @NonNull FocusUiState state) {
        switch (hero.kind) {
            case LIVE:
                if (state.isPaused()) return getString(R.string.home_mode_paused);
                if (!state.isRunning()) return getString(R.string.home_rest_ready);
                return getString(state.isRest() ? R.string.home_rest_until : R.string.home_running_until,
                        HomeTexts.until(requireContext(), state.getEndsAtMillis()));
            case TASK:
                long start = hero.task.getStartMillis();
                if (hero.overdue) return HomeTexts.overdue(requireContext(), hero.task);
                return HomeTexts.hasTime(start)
                        ? getString(R.string.home_next_when, HomeTexts.at(requireContext(), start))
                        : getString(R.string.home_next);
            case RESUME:
                if (!HomeHero.isRoundWaiting(state, FocusTarget.getEntryId())) return getString(R.string.home_next);
                return state.isInfiniteCycles()
                        ? getString(R.string.home_next_round_endless, state.getCurrentCycle())
                        : getString(R.string.home_next_round, state.getCurrentCycle(), state.getTotalCycles());
            default:
                return getString(R.string.home_free_line);
        }
    }

    @NonNull
    private String heroTitle(@NonNull HomeHero hero, boolean firstSession) {
        if (hero.task != null) return hero.task.getTitle();
        if (hero.kind != HomeHero.Kind.FREE && FocusTarget.isSet() && FocusTarget.getTitle() != null) {
            return FocusTarget.getTitle();
        }
        return getString(firstSession ? R.string.home_first_session : R.string.home_free_session);
    }

    private int heroMinutes(@NonNull HomeHero hero, @NonNull FocusUiState state) {
        return hero.task == null ? HomeHero.minutesOf(state)
                : focusSession.firstBlockMinutes(hero.task.getTargetMinutes(), hero.task.getAttributedMinutes());
    }

    /** «Volver a Focus, 14:20», con los segundos en cifras de ancho fijo: el texto no baila. */
    @NonNull
    private CharSequence backToFocus(@NonNull FocusUiState state) {
        String time = FormatHelper.formatTime((int) state.getRemainingMillis(), "mm:ss");
        SpannableString text = new SpannableString(getString(R.string.home_back_to_focus, time));
        int seconds = text.toString().lastIndexOf(time) + time.lastIndexOf(':') + 1;
        text.setSpan(new TabularDigitsSpan(), seconds, seconds + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    private static void put(@NonNull TextView view, @NonNull CharSequence text) {
        if (!TextUtils.equals(text, view.getText())) view.setText(text);
    }

    /** La tarea del pomodoro vivo sube a la primera fila y cuenta sus minutos en directo. */
    private void renderRunningTask(@Nullable FocusUiState state) {
        RunningTask running = RunningTask.of(state, FocusTarget.getEntryId());
        todayTaskAdapter.setRunning(running);
        overdueTaskAdapter.setRunning(running);
    }

    /**
     * Toque en una fila: esa tarea pasa a ser la siguiente, y el botón grande la empieza. Con una sesión en marcha
     * abre Focus, o pregunta si se cambia a la tocada.
     */
    private void onTaskChosen(CalendarEntry entry) {
        FocusUiState state = focusSession.getUiState().getValue();
        if (binding == null || state == null) return;
        if (state.isSessionActive()) {
            onFocusRequested(entry);
            return;
        }
        homeViewModel.setChosenTaskId(entry.getId());
        renderHero();
        binding.homeScroll.smoothScrollTo(0, 0);
        binding.homeHeroTitle.announceForAccessibility(getString(R.string.home_day_and_time,
                binding.homeHeroLine.getText(), binding.homeHeroTitle.getText()));
    }

    /** Cronómetro de una tarea que solo se completa con Pomodoro: dice por qué no se marca y la empieza. */
    private void onLockedTaskTapped(CalendarEntry entry) {
        if (binding == null) return;
        RunningTask running = RunningTask.of(focusSession.getUiState().getValue(), FocusTarget.getEntryId());
        boolean live = running != null && running.entryId == entry.getId();
        int missing = live ? running.missingMinutes(entry.getAttributedMinutes(), entry.getTargetMinutes())
                : PomodoroLock.missingMinutes(entry.getTargetMinutes(), entry.getAttributedMinutes());
        Snackbar.make(binding.getRoot(), getResources().getQuantityString(
                        R.plurals.task_pomodoro_only_missing, missing, missing), Snackbar.LENGTH_LONG)
                .setAnchorView(requireActivity().findViewById(R.id.nav_view))
                .setAction(live ? R.string.widget_focus_timer_open : R.string.task_pomodoro_only_start,
                        v -> onFocusRequested(entry))
                .show();
    }

    /**
     * Ata el ÚNICO timer a esta tarea, arranca su concentración y abre Focus (spec focus-attribution). La
     * tarea que ya está en marcha solo abre Focus; con el pomodoro de otra (o de ninguna) en marcha pregunta
     * antes ({@link FocusSwitchDialog}).
     */
    private void onFocusRequested(CalendarEntry entry) {
        if (binding == null) return;
        FocusUiState state = focusSession.getUiState().getValue();
        if (FocusSwitchDialog.isNeeded(state, entry.getId())) {
            FocusSwitchDialog.show(requireContext(), focusSession, () -> onFocusRequested(entry));
            return;
        }
        if (state == null || !state.isSessionActive()) {
            // Sin proyecto: el final de una sesión con proyecto lo avisa Proyectos, y esta sale de Inicio.
            focusSession.startTaskFocus(new TaskFocusRequest(entry.getId(), entry.getTitle(),
                    entry.getTargetMinutes(), entry.getAttributedMinutes(), entry.isBlockOnFocus(), 0, null, null, 0));
        }
        openFocus();
    }

    /** Arranca una sesión de concentración sólo si el timer está parado (no pisa una en curso). */
    private void startBoundConcentrationIfIdle() {
        // Si el item vinculado trae objetivo de minutos, el pomodoro arranca con esa duración
        // (lo que el usuario eligió en el item); si no, la duración por defecto del timer.
        if (focusSession.startBoundFocusIfIdle()) {
            SoundFeedback.get(requireContext()).playStart();
        }
    }

    /** Botón grande: empieza lo que se lee encima y abre Focus; con sesión viva sólo abre Focus. */
    private void onPlayTapped() {
        FocusUiState state = focusSession.getUiState().getValue();
        if (state == null) return;
        HomeHero hero = hero(state);
        if (hero.task != null) {
            onFocusRequested(hero.task);
            return;
        }
        if (hero.kind != HomeHero.Kind.LIVE) {
            // El botón empieza lo que dice: una sesión suelta no se apunta a la tarea atada de antes.
            if (hero.kind == HomeHero.Kind.FREE) FocusTarget.clear();
            Log.i(TAG, "Timer started");
            if (focusSession.toggle()) {
                SoundFeedback.get(requireContext()).playStart();
            }
        }
        openFocus();
    }

    /** «Pausar» / «Seguir»: como el botón de Focus, también con la pausa limitada del modo bloqueo. */
    private void onPauseTapped() {
        if (focusSession.isPauseSpent()) {
            Toast.makeText(requireContext(), R.string.focus_pause_spent, Toast.LENGTH_SHORT).show();
            return;
        }
        FocusUiState before = focusSession.getUiState().getValue();
        if (before == null || !before.isSessionActive()) return;
        if (focusSession.toggle()) {
            SoundFeedback.get(requireContext()).playStart();
            return;
        }
        SoundFeedback.get(requireContext()).playStop();
        FocusUiState state = focusSession.getUiState().getValue();
        if (state != null && state.isPauseLimited()) FocusPausePopup.show(getChildFragmentManager());
    }

    /** Navega a Focus (u12/u14) sólo desde Home: un doble toque no apila dos Focus. */
    private void openFocus() {
        NavController nav = NavHostFragment.findNavController(this);
        NavDestination current = nav.getCurrentDestination();
        if (current != null && current.getId() == R.id.navigation_home) {
            // El botón es el elemento compartido con la raíz de Focus: crece hasta ocupar la pantalla
            // (y el resto de Home se queda quieto debajo).
            FragmentNavigator.Extras extras = null;
            if (binding != null) {
                extras = new FragmentNavigator.Extras.Builder()
                        .addSharedElement(binding.homePlayButton, ScreenTransitions.FOCUS_SCREEN)
                        .build();
                ScreenTransitions.prepareContainerTransform();
            }
            nav.navigate(R.id.navigation_focus, null, null, extras);
        }
    }

    // ------------------------------------------------------------------ friends / next up

    /**
     * F1-u4: estado «sin cuenta». Con {@link SocialFeature#isAccountEnabled()} y sesión cerrada, la
     * tarjeta de amigos enseña la llamada a la acción y tocarla sigue SocialEntryRouter. Con sesión,
     * la maqueta de siempre (F4). En release no hace nada (la tarjeta sigue GONE).
     */
    private void setUpSocialEntry() {
        if (!SocialFeature.isAccountEnabled()) {
            return;
        }
        SocialEntryViewModel entry = new ViewModelProvider(this).get(SocialEntryViewModel.class);
        socialEntry = entry;
        SocialEntryNavigator.toastFailures(this, entry);
        entry.getEntryStep().observe(getViewLifecycleOwner(), step -> {
            if (step == null) {
                return;
            }
            entry.consumeEntryStep();
            SocialEntryNavigator.go(this, step, entry.getEntryTarget());
        });
        entry.getAccountState().observe(getViewLifecycleOwner(), state -> {
            if (binding == null) {
                return;
            }
            if (state == AccountState.SIGNED_OUT) {
                binding.homeFriendsRow.setOnClickListener(v -> entry.requestEntry());
            } else {
                // F2-u7: con sesión, tocar la fila abre Amigos (F4-u6: con datos reales).
                binding.homeFriendsRow.setOnClickListener(v -> entry.requestEntry(EntryTarget.FRIENDS));
            }
            renderFriendsRow();
        });
    }

    private boolean isSignedOut() {
        return socialEntry != null && socialEntry.getAccountState().getValue() == AccountState.SIGNED_OUT;
    }

    /** Sin cuenta, la invitación; pero no a la vez que «Estudiar con amigos» de Primeros pasos. */
    private void renderFriendsRow() {
        if (binding == null) return;
        if (!isSignedOut()) {
            SocialFeature.applyVisibility(binding.homeFriendsCard);
            if (SocialFeature.isEnabled()) renderFriends(homeViewModel.getSocialSnapshot().getValue());
            return;
        }
        binding.homeFriendsCard.setVisibility(
                firstSteps != null && firstSteps.isShown() ? View.GONE : View.VISIBLE);
        binding.homeFriendsAvatars.setVisibility(View.GONE);
        binding.homeFriendsTitle.setText(R.string.social_cta_title);
        binding.homeFriendsNote.setText(R.string.social_cta_button);
    }

    private void renderGreeting(@Nullable GreetingResolver.Greeting greeting) {
        if (binding == null || greeting == null) {
            return;
        }
        binding.textHome.setText(HomeTexts.greeting(requireContext(), greeting.name));
        // Sobre el dibujo el disco es siempre claro, no del color del perfil.
        binding.homeAvatar.setInitials(greeting.initials);
    }

    /**
     * Avatar de Home: con perfil abre Mi perfil; con sesión pero sin perfil sigue al router (Crear
     * perfil); sin cuenta, o en release, abre el editor del nombre local.
     */
    private void onAvatarClicked() {
        if (SocialFeature.isAccountEnabled()) {
            GreetingResolver.Greeting greeting = homeViewModel.getGreeting().getValue();
            if (greeting != null && greeting.kind == GreetingResolver.Kind.PROFILE) {
                NavOnce.to(NavHostFragment.findNavController(this), R.id.navigation_my_profile, null);
                return;
            }
            if (socialEntry != null
                    && socialEntry.getAccountState().getValue() == AccountState.SIGNED_IN) {
                socialEntry.requestEntry();
                return;
            }
        }
        if (getChildFragmentManager().findFragmentByTag(LocalNameDialog.TAG) == null) {
            LocalNameDialog.newInstance(homeViewModel.getLocalName())
                    .show(getChildFragmentManager(), LocalNameDialog.TAG);
        }
    }

    private void renderFriends(SocialSnapshot snapshot) {
        if (binding == null || snapshot == null || isSignedOut()) {
            return;
        }
        StudyingSummary summary = StudyingSummary.of(snapshot, MAX_FRIEND_AVATARS);
        LinearLayout row = binding.homeFriendsAvatars;
        // Quitar los avatares de una emisión anterior.
        row.removeAllViews();
        row.setVisibility(summary.isNobodyStudying() ? View.GONE : View.VISIBLE);
        if (!summary.hasFriends()) {
            // Sin amigos: una línea que invita (nunca nombres de maqueta).
            binding.homeFriendsTitle.setText(R.string.home_friends_invite_title);
            binding.homeFriendsNote.setText(R.string.home_friends_invite_note);
            return;
        }
        if (summary.isNobodyStudying()) {
            // Con amigos pero sin nadie estudiando: una línea tranquila, sin avatares.
            binding.homeFriendsTitle.setText(R.string.home_friends_label);
            binding.homeFriendsNote.setText(R.string.home_friends_nobody);
            return;
        }
        binding.homeFriendsTitle.setText(studyingNames(summary));
        binding.homeFriendsNote.setText(R.string.home_friends_studying);

        // Discos solapados, cada uno con un anillo del color del fondo. Los nombres ya están en el texto.
        int ring = getResources().getDimensionPixelSize(R.dimen.home_friend_avatar_ring);
        int size = getResources().getDimensionPixelSize(R.dimen.home_friend_avatar_size) + 2 * ring;
        int overlap = getResources().getDimensionPixelSize(R.dimen.home_friend_avatar_overlap);
        List<Friend> shown = summary.getShown();
        for (int i = 0; i < shown.size(); i++) {
            Friend friend = shown.get(i);
            AvatarView avatar = new AvatarView(requireContext());
            String initials = friend.getInitials();
            avatar.setInitials(initials.isEmpty() ? "" : initials.substring(0, 1));
            avatar.setShowOutline(false);
            avatar.setFillColor(AvatarPalette.color(requireContext(), friend.getAvatarColor()));
            avatar.setInitialsColor(AvatarPalette.onColor(requireContext()));
            avatar.setPadding(ring, ring, ring, ring);
            avatar.setBackgroundResource(R.drawable.bg_dot);
            ViewCompat.setBackgroundTintList(avatar,
                    ContextCompat.getColorStateList(requireContext(), R.color.bb_surface));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMarginStart(i == 0 ? -ring : overlap);
            row.addView(avatar, lp);
        }
    }

    /** «Dani», «Dani y Laura» o «Dani, Laura y 2 más». */
    @NonNull
    private String studyingNames(@NonNull StudyingSummary summary) {
        List<String> names = summary.getShownFirstNames();
        int count = summary.getStudyingCount();
        if (count == 1) return names.get(0);
        return count == 2 ? getString(R.string.home_friends_two, names.get(0), names.get(1))
                : getString(R.string.home_friends_more, names.get(0), names.get(1), count - 2);
    }

    /** «A continuación»: el siguiente evento de la semana y cuándo es; sin ninguno, la sección no sale. */
    private void renderNextUp(@Nullable CalendarEntry entry) {
        if (binding == null) {
            return;
        }
        int shown = entry == null ? View.GONE : View.VISIBLE;
        binding.homeNextUpTitle.setVisibility(shown);
        binding.homeNextUpCard.setVisibility(shown);
        if (entry == null) return;
        binding.homeNextUpText.setText(entry.getTitle());
        binding.homeNextUpLabel.setText(HomeTexts.dayAndTime(requireContext(), entry.getStartMillis()));
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        HapticFeedback.lightTap(view);
        if (id == R.id.homePlayButton) {
            onPlayTapped();
        } else if (id == R.id.homePauseButton) {
            onPauseTapped();
        } else if (id == R.id.homeCycleChip) {
            showTimerSettings();
        } else if (id == R.id.homeBellButton) {
            Integer requests = homeViewModel.getBellRequests().getValue();
            if (requests != null && requests != HomeViewModel.BELL_LEGACY) {
                // F5-u7: con perfil, la campana abre la bandeja (ánimos, empujones y solicitudes).
                NavOnce.to(NavHostFragment.findNavController(this), R.id.navigation_inbox, null);
            } else {
                // Sin cuenta o en release: la campana abre los ajustes de notificaciones.
                NavOnce.to(NavHostFragment.findNavController(this), R.id.navigation_notification_settings, null);
            }
        } else if (id == R.id.homeNextUpCard) {
            openCalendarTab();
        } else if (id == R.id.homeAddTaskButton) {
            openQuickAdd();
        } else if (id == R.id.homeShowOverdueButton) {
            overdueExpanded = !overdueExpanded;
            renderOverdue();
        }
    }

    /** Como un toque en la pestaña Calendar (mantiene el estado de la barra inferior). */
    private void openCalendarTab() {
        View nav = requireActivity().findViewById(R.id.nav_view);
        if (nav instanceof BottomNavigationView) {
            ((BottomNavigationView) nav)
                    .setSelectedItemId(R.id.navigation_calendar_month);
        }
    }

    @Override
    public void onDestroyView() {
        // Sin vista no queda nada que deshacer: el aviso, que cuelga de la actividad, se va con ella.
        if (undoBar != null) undoBar.dismiss();
        undoBar = null;
        homeViewModel.confirmRemoval();
        super.onDestroyView();
        binding = null;
    }

    // La detección de primer/segundo plano y el periodo de gracia (FAIL_GRACE_MILLIS) viven en
    // FocusSessionViewModel + FocusBackgroundObserver (a nivel de proceso, u14). El servicio en
    // primer plano lo arranca/para FocusSessionViewModel según el estado de la sesión (u13).

    @Override
    public void onResume() {
        super.onResume();
        // The accessibility service clears the live block flag when it reconnects: re-assert it.
        focusSession.syncBlockState();
        firstSteps.refresh();
        renderGreeting(homeViewModel.getGreeting().getValue());
        binding.homeDateText.setText(HomeTexts.today());
        // Recalcula [startOfToday, endOfToday] (sólo re-dispara la query si el día cambió) y
        // re-ancla la ventana de "Next up" a ahora.
        homeViewModel.refreshToday();
        // "Focus this" desde otra pantalla (p. ej. detalle de proyecto) fija FocusTarget y navega a
        // Home; aquí consumimos el arranque pendiente (una vez) y abrimos Focus.
        if (FocusTarget.consumePendingAutoStart()) {
            startBoundConcentrationIfIdle();
            openFocus();
            return;
        }
        renderHero();
        releaseGoneTarget();
        // Red de seguridad: un resultado de la sesión (premio, fallo, ciclos…) que llegara con el
        // estado guardado sigue pendiente; aquí ya es seguro comitear.
        sessionEvents.recheck();
    }

    /** La tarea atada pudo terminarse o borrarse en otra pantalla (Proyectos, Calendario). */
    private void releaseGoneTarget() {
        FocusUiState state = focusSession.getUiState().getValue();
        if (state == null || state.isSessionActive() || !FocusTarget.isSet()) return;
        int entryId = FocusTarget.getEntryId();
        homeViewModel.whenTaskGone(entryId, () -> {
            // releaseTarget vuelve a mirar: entretanto pudo empezar una sesión.
            releaseTarget(entryId);
            renderHero();
        });
    }

    @Override
    public void OnClosePopup(int popupType) {
    }

    //Método genérico llamado al cerrar los diferentes popups
    @Override
    public void OnClosePopup(int popupType, Object result) {
        try {
            if (popupType == PopupHelper.TIMER_POPUP) {
                Configuration config = (Configuration) result;
                // Antes checkConfigChanges(): descanso desactivado corta el descanso en curso,
                // auto-ciclo desactivado reinicia el contador de ciclos.
                focusSession.onConfigurationChanged(config);
                homeViewModel.updateConfiguration(config);
                Log.i(TAG, "Configuration received: ");
            }
        } catch (ClassCastException e) {
            Log.e(TAG, "Error on closing popup: " + e.getMessage());
        }
    }

    /** «Cambiar el tiempo»: configuración del pomodoro. */
    private void showTimerSettings() {
        timerPopup.setConfiguration(configurationManager.getConfiguration());
        timerPopup.show(getParentFragmentManager(), "popup_tag");
    }
}
