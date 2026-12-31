package com.example.bbettercalendar;


import com.example.bbettercalendar.notifications.NotificationIds;
import androidx.core.app.NotificationManagerCompat;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.example.bbettercalendar.configuration.InitialConfiguration;
import com.example.bbettercalendar.notifications.AskReason;
import com.example.bbettercalendar.notifications.PermissionGate;
import com.example.bbettercalendar.notifications.nudge.NudgeState;
import com.example.bbettercalendar.notifications.task.TaskStartIds;
import com.example.bbettercalendar.notifications.task.TaskStartLauncher;
import com.example.bbettercalendar.ui.focus.FocusSessionViewModel;
import com.example.bbettercalendar.social.SocialFeature;
import com.example.bbettercalendar.social.inbox.InboxItem;
import com.example.bbettercalendar.social.push.FriendsPushHandler;
import com.example.bbettercalendar.social.push.FriendsPushPayload;
import com.example.bbettercalendar.ui.focus.FocusSwitchDialog;
import com.example.bbettercalendar.ui.focus.TaskFocusRequest;
import com.example.bbettercalendar.ui.notifications.NotificationAskSheet;
import com.example.bbettercalendar.ui.social.InboxFragment;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.example.bbettercalendar.ui.social.AcceptInviteSheet;
import com.example.bbettercalendar.ui.social.PendingInviteViewModel;
import com.example.bbettercalendar.ui.welcome.PlanNextSheet;
import com.example.bbettercalendar.ui.welcome.TimeText;
import com.example.bbettercalendar.ui.welcome.WelcomeFragment;
import com.example.bbettercalendar.ui.welcome.WelcomeViewModel;
import com.example.bbettercalendar.welcome.FollowUp;
import com.example.bbettercalendar.welcome.WelcomeFollowUp;
import com.example.bbettercalendar.welcome.WelcomePrefs;
import com.example.bbettercalendar.welcome.WelcomeSetup;
import com.example.bbettercalendar.stats.StatsDAO;

import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.FragmentNavigator;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.example.bbettercalendar.databinding.ActivityMainBinding;
import com.example.bbettercalendar.ui.common.InsetsHelper;
import com.example.bbettercalendar.ui.common.motion.ScreenTransitions;
import com.example.bbettercalendar.ui.focus.CycleCompleteFragment;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

@AndroidEntryPoint
public class MainActivity extends AppCompatActivity {

    /**
     * Extra del deep link de la notificación de deadline de proyecto (spec
     * project-deadlines-progress): id del proyecto que hay que abrir al entrar. Lo pone
     * {@code NotificationSpec.Builder.openProjectDetail()}.
     */
    public static final String EXTRA_OPEN_PROJECT_ID = "open_project_id";

    /**
     * Plan sistema-notificaciones (B): el toque de un aviso del pomodoro (fin de fase o la
     * notificación del servicio) abre la pantalla Focus. Boolean; se consume una vez.
     */
    public static final String EXTRA_OPEN_FOCUS = "open_focus";

    /**
     * rediseno-proyectos 3.8: el boton "Empezar" del aviso de empezar una tarea. Int (id de la tarea);
     * se consume una vez: arranca su sesion de Focus (FocusSessionViewModel.startTaskFocus) y abre Focus.
     */
    public static final String EXTRA_START_TASK_ID = "start_task_id";

    /**
     * u12: destinos de primer nivel = los únicos con barra inferior. Calendar Week cuenta porque es
     * la pestaña Calendar en modo semana (se alterna con Month desde la propia pantalla). Cualquier
     * otro destino (Focus, Cycle complete, All progress, App detail, Project detail…)
     * es secundario: sin barra inferior, con barra superior y vuelta atrás.
     */
    private static final Set<Integer> TOP_LEVEL_DESTINATIONS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    R.id.navigation_home,
                    R.id.navigation_progress,
                    R.id.navigation_calendar_month,
                    R.id.navigation_calendar_week,
                    R.id.navigation_projects,
                    R.id.navigation_blocking)));

    /**
     * Solo debug (u12; u25 puede reutilizarlo): abre un destino secundario al arrancar, para probar
     * la navegación por adb antes de que existan sus entradas reales. SplashActivity lo reenvía.
     * Valores: focus | cycle_complete | all_progress | app_detail. Ver
     * {@link #handleDebugNav(Intent)}.
     */
    public static final String EXTRA_DEBUG_NAV = "bb_debug_nav";
    /** Solo debug: pestaña desde la que se abre {@link #EXTRA_DEBUG_NAV} (home|progress|calendar|projects|blocking). */
    public static final String EXTRA_DEBUG_NAV_FROM = "bb_debug_from";
    /** Solo debug: packageName para {@code app_detail} (por defecto, el de esta app). */
    public static final String EXTRA_DEBUG_NAV_PACKAGE = "bb_debug_pkg";
    /** Solo debug: ARG_CYCLES / ARG_FOCUS_MILLIS de {@code cycle_complete} ({@code --ei} / {@code --el}); sin extras: 4 ciclos de 25 min (u13). */
    public static final String EXTRA_DEBUG_CYCLES = "bb_debug_cycles";
    public static final String EXTRA_DEBUG_FOCUS_MILLIS = "bb_debug_focus_millis";
    /**
     * Solo debug (F5-u7): {@code bb_debug_nav friends_push} publica por {@link FriendsPushHandler#show} el mismo aviso
     * del canal «Amigos» que enseñaría un push real (para el AVD sin FCM): tipo (cheer|nudge|request), nombre de quien
     * lo envía (y su @usuario) e id del elemento de la bandeja.
     */
    public static final String EXTRA_DEBUG_PUSH_TYPE = "bb_debug_push_type";
    public static final String EXTRA_DEBUG_PUSH_FROM = "bb_debug_push_from";
    public static final String EXTRA_DEBUG_PUSH_INBOX = "bb_debug_push_inbox";

    /** Navigator de los destinos {@code <dialog>} (hojas): no cuentan como cambio de pantalla. */
    private static final String DIALOG_NAVIGATOR = "dialog";

    private final String TAG = "MainActivityTAG";
    /** u15: clases de las pestañas (las que reservan la barra inferior con un margen). */
    private final Set<String> topLevelClasses = new HashSet<>();
    /** u15: destino anterior (0 = aún ninguno: la primera llamada del listener no es una navegación). */
    private int lastDestinationId;
    private ActivityMainBinding binding;
    private StatsDAO statsDao;
    private ExecutorService executorService;
    private NavController navController;
    @androidx.annotation.Nullable private PendingInviteViewModel pendingInvite;

    @Inject PermissionGate permissionGate;
    @Inject TaskStartLauncher taskStartLauncher;
    @Inject WelcomePrefs welcomePrefs;
    @Inject WelcomeSetup welcomeSetup;
    @Inject WelcomeFollowUp welcomeFollowUp;

    /** Deja que se asiente lo que acaba de abrirse o cerrarse (otra hoja, la transición a Focus). */
    private static final long SETTLE_DELAY_MILLIS = 700L;
    private final Runnable showNotificationAsk = this::showNotificationAskIfFree;
    private final Runnable showFollowUp = this::showFollowUpIfFree;
    @androidx.annotation.Nullable private Boolean focusSessionActive;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Sin ActionBar (spec frontend-structure-cleanup): la bottom-nav ya dice en qué pantalla estás.
        // El tema (Theme.BBetter.NoActionBar) viene del manifest; sin setTheme en ejecución (u5).
        super.onCreate(savedInstanceState);
        InsetsHelper.enableEdgeToEdge(this);

        // Sesión de pomodoro: FocusSessionViewModel (ámbito de esta Activity, compartido por Home y
        // Focus). Desde u14 su periodo de gracia por segundo plano lo alimenta un observer a nivel
        // de PROCESO (FocusBackgroundObserver + ProcessLifecycleOwner) que registra el propio
        // ViewModel: abrir otra Activity de la app ya no cuenta como salir de ella.

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        // Edge-to-edge (F0-u2): lados en el contenedor, inferior en la bottom nav (su fondo llega
        // hasta el borde). Arriba y abajo de cada destino los pone installFragmentInsets().
        InsetsHelper.apply(binding.container, InsetsHelper.HORIZONTAL);
        InsetsHelper.apply(binding.navView, InsetsHelper.BOTTOM);

        // Iniciar la configuración si no se ha hecho antes
        if (InitialConfiguration.getInstance().getInitializationStatus().getValue() == null) {
            //InitialConfiguration.getInstance().initialize(this);
        }

        // Con FragmentContainerView, obtener el NavController vía el NavHostFragment (no con
        // Navigation.findNavController(activity, id), que puede fallar en onCreate porque la vista
        // del fragment aún no tiene asignado el NavController en su tag).
        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment_activity_main);
        navController = navHostFragment.getNavController();
        NavigationUI.setupWithNavController(binding.navView, navController);
        installFragmentInsets(navHostFragment);
        // Antes del listener de abajo: así la primera pantalla ya sale sin barra inferior.
        if (savedInstanceState == null) openWelcomeIfPending(getIntent());

        // u12: chrome por destino (sustituye al setAppChromeVisible de HomeFragment). El listener
        // se dispara también con el destino actual al registrarlo, así que cubre la recreación.
        // u15: además decide la transición (ScreenTransitions.onNavigate corre antes de que se
        // ejecute la transacción del fragment) y la barra se funde en vez de saltar. Las hojas
        // (destinos <dialog>) no cambian ni la barra ni la transición de la pantalla de debajo.
        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            if (DIALOG_NAVIGATOR.equals(destination.getNavigatorName())) return;
            boolean topLevel = TOP_LEVEL_DESTINATIONS.contains(destination.getId());
            boolean navigated = lastDestinationId != 0;
            if (navigated) {
                ScreenTransitions.onNavigate(navHostFragment.getChildFragmentManager(),
                        TOP_LEVEL_DESTINATIONS.contains(lastDestinationId), topLevel);
            }
            ScreenTransitions.showBottomBar(topLevel, navigated, binding.navView, binding.navDivider);
            InsetsHelper.setBarsOverDark(getWindow(), destination.getId() == R.id.navigation_focus
                    || destination.getId() == R.id.navigation_cycle_complete);
            lastDestinationId = destination.getId();
            scheduleFollowUp();
        });

        openProjectFromIntent(getIntent());
        openInboxFromIntent(getIntent());
        openFocusFromIntent(getIntent());
        startTaskFromIntent(getIntent());
        handleDebugNav(getIntent());
        setUpPendingInvite();
        setUpNotificationAsk();
    }

    /**
     * Permiso de avisos en contexto (bienvenida, fase 1): nunca al abrir la app. Las pantallas llaman a
     * {@link PermissionGate#want} cuando se guarda algo que avisa; el arranque de una sesión se ve aquí.
     */
    private void setUpNotificationAsk() {
        new ViewModelProvider(this).get(FocusSessionViewModel.class).getUiState().observe(this, state -> {
            if (state == null) return;
            boolean active = state.isSessionActive();
            // El primer estado puede ser una sesión que ya corría (giro): eso no es empezar.
            if (active && Boolean.FALSE.equals(focusSessionActive)) permissionGate.want(AskReason.FOCUS_END);
            // Sin estado anterior (app cerrada o recreada a media sesión) vale lo que quedó guardado.
            boolean ended = !active && (focusSessionActive == null
                    ? welcomePrefs.isSessionRunning() : focusSessionActive);
            focusSessionActive = active;
            welcomePrefs.setSessionRunning(active);
            if (ended) onFocusSessionEnded();
        });
        permissionGate.getWanted().observe(this, reason -> scheduleNotificationAsk());
    }

    private void scheduleNotificationAsk() {
        View decor = getWindow().getDecorView();
        decor.removeCallbacks(showNotificationAsk);
        if (permissionGate.getWanted().getValue() != null) {
            decor.postDelayed(showNotificationAsk, SETTLE_DELAY_MILLIS);
        }
    }

    /** Con otro diálogo encima, o fuera de la app, espera: se reintenta al recuperar el foco. */
    private void showNotificationAskIfFree() {
        AskReason reason = permissionGate.getWanted().getValue();
        if (reason == null || !hasWindowFocus() || getSupportFragmentManager().isStateSaved()) return;
        permissionGate.clearWanted();
        if (!permissionGate.shouldOffer(this, reason)) return;
        NotificationAskSheet.newInstance(reason).show(getSupportFragmentManager(), NotificationAskSheet.TAG);
        permissionGate.recordOffer();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) return;
        scheduleNotificationAsk();
        scheduleFollowUp();
    }

    /** Instalación nueva: la bienvenida, por donde se quedó. Un aviso o un enlace que abre otra cosa va antes. */
    private void openWelcomeIfPending(Intent intent) {
        if (!welcomePrefs.isPending() || opensSomethingElse(intent)) return;
        navController.navigate(R.id.navigation_welcome, WelcomeFragment.args(WelcomeViewModel.Mode.SETUP));
    }

    private static boolean opensSomethingElse(@Nullable Intent intent) {
        return intent != null && (intent.hasExtra(EXTRA_START_TASK_ID) || intent.hasExtra(EXTRA_OPEN_FOCUS)
                || intent.hasExtra(EXTRA_OPEN_PROJECT_ID) || intent.hasExtra(FriendsPushHandler.EXTRA_OPEN_INBOX_ID)
                || intent.hasExtra(EXTRA_DEBUG_NAV));
    }

    /** Acaba una sesión, completa o cortada: tras la primera de la bienvenida viene {@link FollowUp}. */
    private void onFocusSessionEnded() {
        welcomePrefs.sessionEnded();
        if (welcomePrefs.isFirstSession() && !welcomePrefs.isSessionCompleted()) {
            welcomeSetup.upcomingNotice(when -> TimeText.toastKept(getApplicationContext(), when));
        }
        scheduleFollowUp();
    }

    private void scheduleFollowUp() {
        View decor = getWindow().getDecorView();
        decor.removeCallbacks(showFollowUp);
        if (welcomeFollowUp.next() != FollowUp.Next.NONE) decor.postDelayed(showFollowUp, SETTLE_DELAY_MILLIS);
    }

    /** Solo desde Inicio o Focus y sin nada encima; si no, espera al siguiente cambio de pantalla o de foco. */
    private void showFollowUpIfFree() {
        NavDestination current = navController.getCurrentDestination();
        if (current == null || !hasWindowFocus() || getSupportFragmentManager().isStateSaved()
                || Boolean.TRUE.equals(focusSessionActive)) return;
        boolean onFocus = current.getId() == R.id.navigation_focus;
        if (!onFocus && current.getId() != R.id.navigation_home) return;
        FollowUp.Next next = welcomeFollowUp.next();
        if (next == FollowUp.Next.ACCOUNT) {
            welcomeFollowUp.openAccountOffer(navController, current.getId());
        } else if (next == FollowUp.Next.PLAN) {
            if (onFocus) navController.popBackStack(R.id.navigation_home, false);
            PlanNextSheet.show(getSupportFragmentManager());
        }
    }

    @Override
    protected void onDestroy() {
        getWindow().getDecorView().removeCallbacks(showNotificationAsk);
        getWindow().getDecorView().removeCallbacks(showFollowUp);
        super.onDestroy();
    }

    /**
     * F2-u8: la invitación que dejó el App Link o el referrer de Play. El ViewModel (ámbito de esta actividad)
     * la resuelve cuando hay perfil y aquí sale la hoja «Añadir a X» (o su callejón sin salida). Se vuelve a
     * mirar en cada {@link #onResume()}. Sin cuenta habilitada (release) no hace nada.
     */
    private void setUpPendingInvite() {
        if (!SocialFeature.isAccountEnabled()) return;
        pendingInvite = new ViewModelProvider(this).get(PendingInviteViewModel.class);
        pendingInvite.getUi().observe(this, ui -> {
            if (ui == null) return;
            pendingInvite.consumeUi();
            if (ui.kind == PendingInviteViewModel.Ui.Kind.ERROR) {
                Toast.makeText(getApplicationContext(), R.string.accept_invite_error, Toast.LENGTH_LONG).show();
            } else if (getSupportFragmentManager().findFragmentByTag(AcceptInviteSheet.TAG) == null) {
                new AcceptInviteSheet().show(getSupportFragmentManager(), AcceptInviteSheet.TAG);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingInvite != null) pendingInvite.check();
    }

    /**
     * Insets de los destinos de navegación (F0-u2), en un solo sitio y sobre la RAÍZ de cada
     * fragment para que su propio fondo llegue bajo las barras:
     * <ul>
     *   <li>arriba, salvo que lleve {@code view_top_bar} (esa barra se encarga en TopBarHelper) o implemente
     *       {@link InsetsHelper.OwnsTopInset};</li>
     *   <li>abajo, solo en los destinos secundarios: en los de primer nivel lo pone la bottom nav, y los que
     *       implementan {@link InsetsHelper.OwnsBottomInset} lo ponen en su scroll.</li>
     * </ul>
     */
    private void installFragmentInsets(@NonNull NavHostFragment host) {
        for (int id : TOP_LEVEL_DESTINATIONS) {
            NavDestination node = navController.getGraph().findNode(id);
            if (node instanceof FragmentNavigator.Destination) {
                topLevelClasses.add(((FragmentNavigator.Destination) node).getClassName());
            }
        }
        // u15: la barra inferior va encima del host (activity_main.xml); su altura se reserva con un
        // margen en la raíz de cada pestaña y se actualiza si la barra cambia de alto (insets, giro).
        binding.navView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) v.post(() -> updateTopLevelMargins(host));
        });
        host.getChildFragmentManager().registerFragmentLifecycleCallbacks(
                new FragmentManager.FragmentLifecycleCallbacks() {
                    @Override
                    public void onFragmentCreated(@NonNull FragmentManager fm, @NonNull Fragment f,
                                                  Bundle savedInstanceState) {
                        // u15: las pantallas que no llaman a ScreenTransitions.apply en su onCreate
                        // (las sociales) reciben aquí las mismas transiciones.
                        if (!(f instanceof DialogFragment)) ScreenTransitions.applyIfMissing(f);
                    }

                    @Override
                    public void onFragmentViewCreated(@NonNull FragmentManager fm,
                                                      @NonNull Fragment f, @NonNull View v,
                                                      Bundle savedInstanceState) {
                        // F1-u4: las hojas (destinos <dialog>) tratan sus propios insets.
                        if (f instanceof DialogFragment) return;
                        if (topLevelClasses.contains(f.getClass().getName())) {
                            setBottomMargin(v, bottomBarHeight());
                        }
                        int sides = 0;
                        if (v.findViewById(R.id.topBar) == null && !(f instanceof InsetsHelper.OwnsTopInset)) {
                            sides |= InsetsHelper.TOP;
                        }
                        if (!topLevelClasses.contains(f.getClass().getName())
                                && !(f instanceof InsetsHelper.OwnsBottomInset)) {
                            sides |= InsetsHelper.BOTTOM;
                        }
                        if (f instanceof InsetsHelper.LiftsWithIme) {
                            InsetsHelper.applyWithIme(v, sides);
                        } else if (sides != 0) {
                            InsetsHelper.apply(v, sides);
                        }
                    }
                }, false);
    }

    /** Alto que tapa la barra inferior (con su divisor y el inset del sistema que ya lleva dentro). */
    private int bottomBarHeight() {
        return binding.navView.getHeight() + binding.navDivider.getHeight();
    }

    private void updateTopLevelMargins(@NonNull NavHostFragment host) {
        if (binding == null || !host.isAdded()) return;
        int height = bottomBarHeight();
        for (Fragment f : host.getChildFragmentManager().getFragments()) {
            View v = f.getView();
            if (v != null && topLevelClasses.contains(f.getClass().getName())) setBottomMargin(v, height);
        }
    }

    private static void setBottomMargin(@NonNull View v, int margin) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams
                && ((ViewGroup.MarginLayoutParams) lp).bottomMargin != margin) {
            ((ViewGroup.MarginLayoutParams) lp).bottomMargin = margin;
            v.setLayoutParams(lp);
        }
    }

    // El Intent de la notificación lleva CLEAR_TOP y el launchMode por defecto es standard, así que
    // puede llegar por cualquiera de los dos caminos: recreando la Activity (onCreate) o
    // reentregado a la instancia viva (onNewIntent). Hay que atender los dos.
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openProjectFromIntent(intent);
        openInboxFromIntent(intent);
        openFocusFromIntent(intent);
        startTaskFromIntent(intent);
        handleDebugNav(intent);
    }

    /**
     * EXTRA_START_TASK_ID: arranca la sesion de Focus de la tarea del aviso y abre Focus.
     * Si la sesion en marcha es de otra tarea pregunta antes; si es de esta, solo abre Focus. Consumido.
     */
    private void startTaskFromIntent(Intent intent) {
        if (intent == null || navController == null) return;
        int entryId = intent.getIntExtra(EXTRA_START_TASK_ID, 0);
        if (entryId <= 0) return;
        intent.removeExtra(EXTRA_START_TASK_ID);
        androidx.core.app.NotificationManagerCompat.from(this)
                .cancel(TaskStartIds.notificationId(entryId));
        FocusSessionViewModel session = new ViewModelProvider(this).get(FocusSessionViewModel.class);
        taskStartLauncher.prepare(entryId, request -> {
            if (isFinishing() || isDestroyed()) return;
            if (request != null && FocusSwitchDialog.isNeeded(session.getUiState().getValue(), entryId)) {
                FocusSwitchDialog.show(this, session, () -> startTaskAndOpenFocus(session, request));
                return;
            }
            startTaskAndOpenFocus(session, request);
        });
    }

    /** {@code request} null: la tarea ya no existe o esta hecha; solo abre Focus. */
    private void startTaskAndOpenFocus(FocusSessionViewModel session, @Nullable TaskFocusRequest request) {
        if (request != null) session.startTaskFocus(request);
        NavDestination current = navController.getCurrentDestination();
        if (current != null && current.getId() == R.id.navigation_focus) return;
        navController.navigate(R.id.navigation_focus, null,
                new androidx.navigation.NavOptions.Builder().setLaunchSingleTop(true).build());
    }

    /**
     * Plan sistema-notificaciones (B): {@link #EXTRA_OPEN_FOCUS} abre Focus (singleTop: si ya está
     * a la vista no se apila otra). Consumido para que una recreación no vuelva a navegar.
     */
    private void openFocusFromIntent(Intent intent) {
        if (intent == null || navController == null
                || !intent.getBooleanExtra(EXTRA_OPEN_FOCUS, false)) return;
        intent.removeExtra(EXTRA_OPEN_FOCUS);
        NavDestination current = navController.getCurrentDestination();
        if (current != null && current.getId() == R.id.navigation_focus) return;
        navController.navigate(R.id.navigation_focus, null,
                new androidx.navigation.NavOptions.Builder().setLaunchSingleTop(true).build());
    }

    /**
     * Debug-only entry point to the secondary destinations (u12). Example:
     * {@code adb shell am start -n io.github.thaguille.bbettercalendar/com.example.bbettercalendar.configuration.SplashActivity
     * --es bb_debug_nav app_detail --es bb_debug_from progress --es bb_debug_pkg com.android.chrome}.
     * No-op in release (BuildConfig.DEBUG) and consumed so a recreation doesn't navigate again.
     */
    private void handleDebugNav(Intent intent) {
        if (!BuildConfig.DEBUG || intent == null || navController == null) return;
        String target = intent.getStringExtra(EXTRA_DEBUG_NAV);
        if (target == null) return;
        String from = intent.getStringExtra(EXTRA_DEBUG_NAV_FROM);
        String pkg = intent.getStringExtra(EXTRA_DEBUG_NAV_PACKAGE);
        intent.removeExtra(EXTRA_DEBUG_NAV);
        intent.removeExtra(EXTRA_DEBUG_NAV_FROM);
        intent.removeExtra(EXTRA_DEBUG_NAV_PACKAGE);

        if (from != null) {
            int tab = debugTab(from);
            // Como un toque en la pestaña: así la vuelta atrás se prueba desde otro origen.
            if (tab != 0) binding.navView.setSelectedItemId(tab);
        }
        Bundle args = null;
        int destination;
        switch (target) {
            case "focus": destination = R.id.navigation_focus; break;
            case "cycle_complete":
                destination = R.id.navigation_cycle_complete;
                args = new Bundle();
                args.putInt(CycleCompleteFragment.ARG_CYCLES, intent.getIntExtra(EXTRA_DEBUG_CYCLES, 4));
                args.putLong(CycleCompleteFragment.ARG_FOCUS_MILLIS,
                        intent.getLongExtra(EXTRA_DEBUG_FOCUS_MILLIS, 25L * 60_000L));
                intent.removeExtra(EXTRA_DEBUG_CYCLES);
                intent.removeExtra(EXTRA_DEBUG_FOCUS_MILLIS);
                break;
            case "friends_push":
                debugFriendsPush(intent);
                return;
            case "all_progress": destination = R.id.navigation_all_progress; break;
            case "app_detail":
                destination = R.id.navigation_app_detail;
                args = new Bundle();
                args.putString("packageName", pkg != null ? pkg : getPackageName());
                break;
            default: return;
        }
        navController.navigate(destination, args);
    }

    /** Ruta de depuracion {@code friends_push}: construye el FriendsPushPayload y lo enseña como el servicio real. */
    private void debugFriendsPush(Intent intent) {
        String type = intent.getStringExtra(EXTRA_DEBUG_PUSH_TYPE);
        String from = intent.getStringExtra(EXTRA_DEBUG_PUSH_FROM);
        String inboxId = intent.getStringExtra(EXTRA_DEBUG_PUSH_INBOX);
        intent.removeExtra(EXTRA_DEBUG_PUSH_TYPE);
        intent.removeExtra(EXTRA_DEBUG_PUSH_FROM);
        intent.removeExtra(EXTRA_DEBUG_PUSH_INBOX);
        InboxItem.Type parsed = InboxItem.Type.fromWire(type);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (parsed == null || user == null) return;
        String name = from == null || from.isEmpty() ? "Bob" : from;
        String id = inboxId == null || inboxId.isEmpty() ? parsed.wire + "_" + name : inboxId;
        FriendsPushHandler.show(this, new FriendsPushPayload(parsed, user.getUid(), id, name, name.toLowerCase()));
    }

    /**
     * F5-u7: el toque de una notificacion del canal «Amigos» ({@link FriendsPushHandler#EXTRA_OPEN_INBOX_ID}) abre la
     * bandeja con ese aviso leido. El extra se consume: una rotacion no la abre otra vez.
     */
    private void openInboxFromIntent(Intent intent) {
        if (intent == null || navController == null) return;
        String inboxId = intent.getStringExtra(FriendsPushHandler.EXTRA_OPEN_INBOX_ID);
        if (inboxId == null) return;
        intent.removeExtra(FriendsPushHandler.EXTRA_OPEN_INBOX_ID);
        if (!SocialFeature.isAccountEnabled()) return;
        Bundle args = new Bundle();
        args.putString(InboxFragment.ARG_OPEN_ID, inboxId);
        navController.navigate(R.id.navigation_inbox, args,
                new androidx.navigation.NavOptions.Builder().setLaunchSingleTop(true).build());
    }

    private static int debugTab(String name) {
        switch (name) {
            case "home": return R.id.navigation_home;
            case "progress": return R.id.navigation_progress;
            case "calendar": return R.id.navigation_calendar_month;
            case "projects": return R.id.navigation_projects;
            case "blocking": return R.id.navigation_blocking;
            default: return 0;
        }
    }

    private void openProjectFromIntent(Intent intent) {
        if (intent == null || navController == null) return;
        int projectId = intent.getIntExtra(EXTRA_OPEN_PROJECT_ID, 0);
        if (projectId <= 0) return;
        // Consumido: sin esto una rotación (o cualquier recreación) volvería a navegar al detalle
        // y el usuario no podría salir de él.
        intent.removeExtra(EXTRA_OPEN_PROJECT_ID);

        Bundle args = new Bundle();
        args.putInt("projectId", projectId);
        navController.navigate(R.id.action_global_project_detail, args);
    }

    @Override
    protected void onStart() {
        super.onStart();
        NudgeState.markAppOpened(this); // avisos diarios: corta los «ignorados» (retirada tras 3)
        NotificationManagerCompat posted = NotificationManagerCompat.from(this);
        for (int id : NotificationIds.SEEN_IN_APP) posted.cancel(id);
    }
}