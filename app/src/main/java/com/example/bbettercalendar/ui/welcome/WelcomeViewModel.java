package com.example.bbettercalendar.ui.welcome;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.notifications.PermissionGate;
import com.example.bbettercalendar.notifications.PermissionHelper;
import com.example.bbettercalendar.projects.Callback;
import com.example.bbettercalendar.stats.WeeklyGoalStore;
import com.example.bbettercalendar.ui.common.SingleEvent;
import com.example.bbettercalendar.ui.focus.TaskFocusRequest;
import com.example.bbettercalendar.welcome.DistractingApps;
import com.example.bbettercalendar.welcome.SessionTimes;
import com.example.bbettercalendar.welcome.WelcomeGoal;
import com.example.bbettercalendar.welcome.WelcomePrefs;
import com.example.bbettercalendar.welcome.WelcomeSetup;
import com.example.bbettercalendar.welcome.WelcomeSteps;
import com.example.bbettercalendar.welcome.WelcomeSteps.Step;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

/** Por dónde va la bienvenida y lo que se ha elegido en ella. Lo contestado se guarda en cada paso. */
@HiltViewModel
public class WelcomeViewModel extends AndroidViewModel {

    public enum Mode {
        /** La primera vez: guarda el paso y, al acabar, empiezan «Primeros pasos» y lo que sigue a la sesión. */
        SETUP,
        /** «Ver la bienvenida otra vez». */
        REPLAY,
        /** Solo el último paso: «Primera sesión» desde Inicio. */
        SESSION
    }

    static final String ARG_MODE = "mode";
    private static final String KEY_STEP = "step";
    private static final String KEY_WHAT = "what";
    private static final String KEY_INPUT = "input";
    private static final String KEY_MINUTES = "minutes";
    private static final String KEY_APPS = "apps";
    private static final String KEY_BOOKED = "booked";

    /** «Otra cosa»: lo escribe la persona. */
    static final int WHAT_OTHER = 3;
    private static final int[] WHATS = {
            R.string.welcome_what_notes, R.string.welcome_what_homework, R.string.welcome_what_read};
    /** Hasta 20, lo que dura una concentración de fábrica: una más larga se partiría en dos con descanso. */
    static final int[] MINUTES = {10, 15, 20};
    private static final int SUGGESTED_APPS = 4;

    private final SavedStateHandle saved;
    private final WelcomePrefs prefs;
    private final WelcomeSetup setup;
    private final WeeklyGoalStore weeklyGoal;
    private final PermissionGate permissionGate;
    private final ExecutorService io;
    private final Mode mode;

    private final MutableLiveData<Step> step = new MutableLiveData<>();
    private final MutableLiveData<List<DistractingApps.App>> apps = new MutableLiveData<>();
    private final MutableLiveData<SingleEvent<TaskFocusRequest>> sessionReady = new MutableLiveData<>();
    private final MutableLiveData<SingleEvent<Boolean>> limitReady = new MutableLiveData<>();
    private boolean working;

    @Inject
    public WelcomeViewModel(@NonNull Application application, SavedStateHandle saved, WelcomePrefs prefs,
                            WelcomeSetup setup, WeeklyGoalStore weeklyGoal, PermissionGate permissionGate,
                            @IoExecutor ExecutorService io) {
        super(application);
        this.saved = saved;
        this.prefs = prefs;
        this.setup = setup;
        this.weeklyGoal = weeklyGoal;
        this.permissionGate = permissionGate;
        this.io = io;
        String requested = saved.get(ARG_MODE);
        mode = requested == null ? Mode.SETUP : Mode.valueOf(requested);
        if (saved.get(KEY_MINUTES) == null) prefill();
        step.setValue(firstStep());
    }

    private Step firstStep() {
        if (mode == Mode.SESSION) return Step.START;
        String current = saved.get(KEY_STEP);
        if (current != null) return Step.valueOf(current);
        return mode == Mode.SETUP ? prefs.step() : Step.COVER;
    }

    /** Lo que ya eligió, si vuelve a pasar por aquí. */
    private void prefill() {
        saved.set(KEY_MINUTES, prefs.sessionMinutes());
        String title = prefs.sessionTitle();
        String project = prefs.sessionProjectName();
        if (prefs.goal() == WelcomeGoal.PROJECT) {
            saved.set(KEY_INPUT, project == null ? "" : project);
        } else if (title != null) {
            for (int i = 0; i < WHATS.length; i++) {
                if (title.equals(getApplication().getString(WHATS[i]))) {
                    saved.set(KEY_WHAT, i);
                    return;
                }
            }
            saved.set(KEY_WHAT, WHAT_OTHER);
            saved.set(KEY_INPUT, title);
        }
    }

    public Mode mode() {
        return mode;
    }

    // ---- pasos ----

    public LiveData<Step> getStep() {
        return step;
    }

    void next() {
        show(WelcomeSteps.next(current()));
    }

    /** False en el primer paso: quien lo pide decide si se sale. */
    boolean back() {
        Step previous = mode == Mode.SESSION ? null : WelcomeSteps.previous(current());
        if (previous == null) return false;
        show(previous);
        return true;
    }

    Step current() {
        return step.getValue();
    }

    private void show(Step target) {
        saved.set(KEY_STEP, target.name());
        if (mode == Mode.SETUP) prefs.setStep(target);
        step.setValue(target);
    }

    /** Fuera de la bienvenida, termine como termine. */
    void finish() {
        if (mode == Mode.SETUP) prefs.finish(System.currentTimeMillis());
    }

    // ---- respuestas ----

    @Nullable
    WelcomeGoal goal() {
        return prefs.goal();
    }

    void setGoal(@NonNull WelcomeGoal goal) {
        prefs.setGoal(goal);
    }

    LiveData<Integer> getWeeklyGoal() {
        return weeklyGoal.observeGoal();
    }

    void setWeeklyGoal(int days) {
        weeklyGoal.setGoal(days);
    }

    int hourMinutes() {
        return prefs.hourMinutes();
    }

    void setHourMinutes(int minutes) {
        prefs.setHourMinutes(minutes);
    }

    /**
     * Ha contestado a los avisos. Un «no» cuenta como un ofrecimiento, así la primera sesión no vuelve a
     * preguntar; un «sí» deja puesta la cita.
     */
    void answerNotice(boolean granted) {
        if (granted) {
            saved.set(KEY_BOOKED, true);
            setup.bookNotice();
            return;
        }
        // En la bienvenida de verdad la única cita posible es la de este paso; al repasarla, solo la de ahora.
        if (mode == Mode.SETUP || Boolean.TRUE.equals(saved.get(KEY_BOOKED))) setup.cancelNotice();
        saved.set(KEY_BOOKED, false);
        if (!PermissionHelper.notificationsGranted(getApplication()) && prefs.countNoticeAsk()) {
            permissionGate.recordOffer();
        }
    }

    /** Cuándo avisa la cita que se ha puesto al pasar por aquí, o null. */
    void upcomingNotice(@NonNull Callback<Long> callback) {
        if (mode == Mode.SETUP || Boolean.TRUE.equals(saved.get(KEY_BOOKED))) setup.upcomingNotice(callback);
        else callback.onResult(null);
    }

    // ---- primera sesión ----

    /** True: el último paso elige una app que limitar en vez de una sesión. */
    boolean limitsAnApp() {
        return mode != Mode.SESSION && goal() == WelcomeGoal.PHONE;
    }

    /** True: se escribe la tarea o el proyecto; si no, se elige de una lista. */
    boolean typesTitle() {
        return goal() == WelcomeGoal.TASKS || goal() == WelcomeGoal.PROJECT;
    }

    int what() {
        Integer what = saved.get(KEY_WHAT);
        return what == null ? 0 : what;
    }

    void setWhat(int what) {
        saved.set(KEY_WHAT, what);
    }

    @NonNull
    String input() {
        String input = saved.get(KEY_INPUT);
        return input == null ? "" : input;
    }

    void setInput(@NonNull String input) {
        saved.set(KEY_INPUT, input);
    }

    int minutes() {
        Integer minutes = saved.get(KEY_MINUTES);
        return minutes == null ? WelcomePrefs.DEFAULT_MINUTES : minutes;
    }

    void setMinutes(int minutes) {
        saved.set(KEY_MINUTES, minutes);
    }

    boolean canStart() {
        return (!typesTitle() && what() != WHAT_OTHER) || !input().trim().isEmpty();
    }

    /** La sesión está creada y lista para arrancar en Focus. */
    LiveData<SingleEvent<TaskFocusRequest>> getSessionReady() {
        return sessionReady;
    }

    void startSession() {
        if (working || !canStart()) return;
        working = true;
        boolean project = goal() == WelcomeGoal.PROJECT;
        String typed = input().trim();
        String title = project ? getApplication().getString(R.string.welcome_start_project_task)
                : typesTitle() || what() == WHAT_OTHER ? typed : getApplication().getString(WHATS[what()]);
        setup.startSession(title, minutes(), project ? typed : null, request -> {
            working = false;
            sessionReady.setValue(new SingleEvent<>(request));
        });
    }

    // ---- primer límite ----

    LiveData<List<DistractingApps.App>> getApps() {
        return apps;
    }

    @NonNull
    ArrayList<String> selectedApps() {
        ArrayList<String> selected = saved.get(KEY_APPS);
        return selected == null ? new ArrayList<>() : selected;
    }

    void selectApp(@NonNull String packageName) {
        saved.set(KEY_APPS, new ArrayList<>(Collections.singletonList(packageName)));
    }

    /** Las del selector: entran en la lista, delante, y quedan elegidas. */
    void selectPicked(@NonNull List<String> packages) {
        saved.set(KEY_APPS, new ArrayList<>(packages));
        loadApps();
    }

    void loadApps() {
        List<String> selected = selectedApps();
        io.execute(() -> {
            List<DistractingApps.App> out = new ArrayList<>();
            List<DistractingApps.App> suggested = DistractingApps.suggest(getApplication(), SUGGESTED_APPS);
            for (String pkg : selected) {
                if (indexOf(suggested, pkg) >= 0) continue;
                DistractingApps.App app = DistractingApps.load(getApplication(), pkg);
                if (app != null) out.add(app);
            }
            out.addAll(suggested);
            apps.postValue(out.size() > Math.max(SUGGESTED_APPS, selected.size())
                    ? trim(out, selected) : out);
        });
    }

    /** Se queda con las elegidas y rellena hasta cuatro con las sugeridas. */
    private static List<DistractingApps.App> trim(List<DistractingApps.App> all, List<String> selected) {
        List<DistractingApps.App> kept = new ArrayList<>();
        int room = Math.max(0, SUGGESTED_APPS - selected.size());
        for (DistractingApps.App app : all) {
            if (selected.contains(app.packageName) || room-- > 0) kept.add(app);
        }
        return kept;
    }

    private static int indexOf(List<DistractingApps.App> apps, String packageName) {
        for (int i = 0; i < apps.size(); i++) if (apps.get(i).packageName.equals(packageName)) return i;
        return -1;
    }

    LiveData<SingleEvent<Boolean>> getLimitReady() {
        return limitReady;
    }

    void limitSelected() {
        List<String> selected = selectedApps();
        if (working || selected.isEmpty()) return;
        working = true;
        setup.limitApps(selected, () -> {
            working = false;
            limitReady.setValue(new SingleEvent<>(Boolean.TRUE));
        });
    }

    static int minutesIndex(int minutes) {
        return Math.max(0, Arrays.binarySearch(MINUTES, minutes));
    }

    static int hourChip(int minutes) {
        return minutes == SessionTimes.MORNING ? 0 : minutes == SessionTimes.AFTERNOON ? 1
                : minutes == SessionTimes.NIGHT ? 2 : -1;
    }
}
