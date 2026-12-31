package com.example.bbettercalendar.ui.home;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.Transformations;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.calendarEntries.CompletionStamp;
import com.example.bbettercalendar.calendarEntries.PomodoroLock;
import com.example.bbettercalendar.calendarEntries.RecurrenceMaterializer;
import com.example.bbettercalendar.configuration.Configuration;
import com.example.bbettercalendar.configuration.ConfigurationManager;
import com.example.bbettercalendar.configuration.InitialConfiguration;
import com.example.bbettercalendar.database.DbWriteExecutor;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.helpers.FormatHelper;
import com.example.bbettercalendar.popups.RepetitionSpec;
import com.example.bbettercalendar.projects.Project;
import com.example.bbettercalendar.projects.ProjectDAO;
import com.example.bbettercalendar.social.SocialFeature;
import com.example.bbettercalendar.social.SocialRepository;
import com.example.bbettercalendar.social.SocialSnapshot;
import com.example.bbettercalendar.social.account.SocialPrefs;
import com.example.bbettercalendar.social.friends.FriendsRepository;
import com.example.bbettercalendar.social.inbox.InboxRepository;
import com.example.bbettercalendar.ui.social.InboxRows;
import com.example.bbettercalendar.social.profile.Profile;
import com.example.bbettercalendar.social.profile.ProfileRepository;
import com.example.bbettercalendar.social.profile.ProfileState;
import com.example.bbettercalendar.stats.FocusAttributionRepository;
import com.example.bbettercalendar.stats.FocusEventDAO;
import com.example.bbettercalendar.stats.FocusSessionRepository;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import com.example.bbettercalendar.notifications.event.EventReminderScheduler;
import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

@HiltViewModel
public class HomeViewModel extends AndroidViewModel {

    private static final long DAY_MILLIS = 24L * 60 * 60 * 1000;

    private final String TAG = "HomeFragmentTag";
    // Saludo y avatar (F1-u8): perfil de la cuenta > nombre local > saludo genérico.
    private final MediatorLiveData<GreetingResolver.Greeting> greeting = new MediatorLiveData<>();
    private final MutableLiveData<String> localName = new MutableLiveData<>();
    private final SocialPrefs socialPrefs;
    private final LiveData<ProfileState> profileState;
    /** F2-u8: valor de {@link #getBellRequests()} cuando la campana va «como antes» (sin perfil o en release). */
    public static final int BELL_LEGACY = -1;
    // Solicitudes de amistad pendientes si hay perfil; BELL_LEGACY si no (punto fijo y aviso «pronto»).
    private final MediatorLiveData<Integer> bellRequests = new MediatorLiveData<>();
    // Los contadores de hoy viven en FocusSessionRepository (singleton): los escribe la sesión de
    // pomodoro (FocusSessionViewModel, ámbito de actividad) aunque Home no esté en pantalla.
    private final LiveData<String> todayFailsText;
    private final LiveData<String> todayTimeStudiedText;
    private ExecutorService ioExecutor;
    private ExecutorService dbWriteExecutor;
    private FocusEventDAO focusEventDao;
    private final FocusSessionRepository focusSessionRepository;
    private CalendarEntryDAO calendarEntryDao;
    private FocusAttributionRepository focusAttributionRepository;
    public ConfigurationManager configManager;

    // --- "Today" task list (spec tasks-home-today) ---
    // Trigger [startOfToday, endOfToday]: sólo se re-emite cuando el día cambia con la app
    // abierta (ver refreshToday()) -- el propio LiveData de Room ya se invalida sola en
    // cualquier escritura a calendarEntry, así que no hace falta forzarla desde onResume
    // (repository-layer-consolidation, T2: ver data-model.md invariante de invalidación).
    private final MutableLiveData<long[]> todayRange = new MutableLiveData<>();
    private final LiveData<List<CalendarEntry>> todayTasks;
    // Lista de hoy enriquecida con los minutos atribuidos por tarea (spec focus-attribution),
    // ahora observando también focus_event (spec repository-layer-consolidation) -- es la que
    // observa el fragment.
    private final LiveData<List<CalendarEntry>> todayTasksEnriched;
    private final LiveData<List<CalendarEntry>> overdueTasks;
    // Las mismas sin la que se acaba de quitar, mientras se puede deshacer.
    private final MediatorLiveData<List<CalendarEntry>> overdueShown = new MediatorLiveData<>();
    @Nullable private CalendarEntry removing;
    private int hiddenOverdueId;
    private int chosenTaskId;
    // Ha completado alguna concentración: «Tu primera sesión» solo sale si no. null hasta leerlo.
    private final MutableLiveData<Boolean> everFocused = new MutableLiveData<>();

    // --- u13 (migración visual): proyecto de cada fila, "Next up" y amigos ---
    private final LiveData<List<Project>> projects;
    private final SocialRepository socialRepository;
    private final EventReminderScheduler eventReminderScheduler;
    // Avisos de la fecha límite de una tarea (DB v18): siguen a hecha / pendiente / retirada.
    private final com.example.bbettercalendar.notifications.task.TaskDeadlineScheduler taskDeadlineScheduler;
    // [ahora, ahora + 7 días]: se re-ancla en refreshToday() (onResume) para que "Next up" no se
    // quede en un evento que ya empezó.
    private final MutableLiveData<long[]> nextUpRange = new MutableLiveData<>();
    private final LiveData<CalendarEntry> nextUp;

    @Inject
    public HomeViewModel(@NonNull Application application, FocusEventDAO focusEventDao,
                         CalendarEntryDAO calendarEntryDao, ConfigurationManager configManager,
                         FocusAttributionRepository focusAttributionRepository,
                         EventReminderScheduler eventReminderScheduler,
                         com.example.bbettercalendar.notifications.task.TaskDeadlineScheduler taskDeadlineScheduler,
                         FocusSessionRepository focusSessionRepository,
                         ProjectDAO projectDao,
                         SocialRepository socialRepository,
                         ProfileRepository profileRepository,
                         FriendsRepository friendsRepository,
                         InboxRepository inboxRepository,
                         SocialPrefs socialPrefs,
                         @IoExecutor ExecutorService ioExecutor,
                         @DbWriteExecutor ExecutorService dbWriteExecutor) {
        super(application);
        this.eventReminderScheduler = eventReminderScheduler;
        this.taskDeadlineScheduler = taskDeadlineScheduler;
        this.socialPrefs = socialPrefs;
        // Sin cuenta habilitada (release) el perfil no se observa: solo manda el nombre local.
        this.profileState = SocialFeature.isAccountEnabled() ? profileRepository.observeMine() : null;
        bellRequests.setValue(BELL_LEGACY);
        if (profileState != null) {
            LiveData<Integer> pending = friendsRepository.pendingIncomingCount();
            LiveData<Integer> unread = inboxRepository.unreadCount();
            bellRequests.addSource(profileState,
                    state -> recomputeBell(state, pending.getValue(), unread.getValue()));
            bellRequests.addSource(pending,
                    count -> recomputeBell(profileState.getValue(), count, unread.getValue()));
            bellRequests.addSource(unread,
                    count -> recomputeBell(profileState.getValue(), pending.getValue(), count));
        }
        greeting.setValue(GreetingResolver.resolve(null, 0, null));
        greeting.addSource(localName, name -> recomputeGreeting());
        if (profileState != null) {
            greeting.addSource(profileState, state -> recomputeGreeting());
        }
        socialPrefs.readLocalName(localName::postValue);
        this.focusEventDao = focusEventDao;
        this.calendarEntryDao = calendarEntryDao;
        this.focusAttributionRepository = focusAttributionRepository;
        this.focusSessionRepository = focusSessionRepository;
        this.socialRepository = socialRepository;
        this.projects = projectDao.observeAll();
        this.ioExecutor = ioExecutor;
        this.dbWriteExecutor = dbWriteExecutor;
        this.configManager = configManager;
        // Valores "pelados" (sin frase): la fila compacta de stats ya pinta su label al lado
        // (spec tasks-home-today) y la frase completa duplicaba esa etiqueta.
        todayFailsText = Transformations.map(focusSessionRepository.getTodayFails(),
                fails -> String.valueOf(fails));
        todayTimeStudiedText = Transformations.map(focusSessionRepository.getTodayTimeStudiedMillis(),
                millis -> FormatHelper.formatTime(millis, "HH:mm"));

        todayTasks = Transformations.switchMap(todayRange, range -> {
            if (range == null) {
                return emptyEntryList();
            }
            return Transformations.map(
                    calendarEntryDao.getEventsBetween(range[0], range[1]),
                    HomeViewModel::filterAndSortTasks);
        });
        todayTasksEnriched = focusAttributionRepository.enrich(todayTasks);
        // Con sus minutos: una atrasada que solo se completa con Pomodoro también se empieza desde aquí.
        overdueTasks = focusAttributionRepository.enrich(Transformations.switchMap(todayRange, range ->
                Transformations.map(calendarEntryDao.getUndoneTasksBefore(range[0]),
                        HomeViewModel::collapseOverdue)));
        overdueShown.addSource(overdueTasks, tasks -> showOverdue());
        nextUp = Transformations.switchMap(nextUpRange, range -> {
            if (range == null) {
                return new MutableLiveData<>();
            }
            return Transformations.map(
                    calendarEntryDao.getEventsBetween(range[0], range[1]),
                    entries -> pickNextUp(entries, range[0]));
        });
        refreshToday();


        // Observador que se activa cuando la base de datos se ha inicializado en la clase InitialConfiguration
        /*Observer<Boolean> initializationObserver = new Observer<Boolean>() {
            @Override
            public void onChanged(Boolean initialized) {
                if (initialized) {
                    executorService.execute(new Runnable() {
                            @Override
                            public void run() {
                                Stats initialStats = statsDao.getStats();
                                setInitialTexts(initialStats);
                        }
                    });
                    // Elimina el observador una vez que la condición se ha cumplido
                    InitialConfiguration.getInstance().getInitializationStatus().removeObserver(this);
                }
            }
        };
        InitialConfiguration.getInstance().getInitializationStatus().observeForever(initializationObserver);*/
        // Antes setInitialTexts(): relee Stats en el executor y publica con postValue.
        focusSessionRepository.refreshToday();

    }

    // ------------------------ "Today" task list (spec tasks-home-today) ------------------------

    /**
     * Solo tareas: las pendientes que solo se completan con Pomodoro, el resto de pendientes y las hechas;
     * dentro de cada grupo por hora ascendente. (La que está en marcha la sube TodayTaskAdapter.)
     */
    // Package-private para los tests JVM.
    static List<CalendarEntry> filterAndSortTasks(List<CalendarEntry> entries) {
        List<CalendarEntry> tasks = new ArrayList<>();
        if (entries != null) {
            for (CalendarEntry entry : entries) {
                if (entry.getType() == AddEventActivity.TYPE_TASK) {
                    tasks.add(entry);
                }
            }
        }
        Collections.sort(tasks, (a, b) -> {
            if (a.isDone() != b.isDone()) {
                return a.isDone() ? 1 : -1;
            }
            if (!a.isDone() && a.isPomodoroOnly() != b.isPomodoroOnly()) {
                return a.isPomodoroOnly() ? -1 : 1;
            }
            return Long.compare(a.getStartMillis(), b.getStartMillis());
        });
        return tasks;
    }

    /**
     * Colapsa la lista de atrasadas (spec tasks-recurrence): una serie recurrente ignorada N días
     * no debe apilar N filas. Las ocurrencias de una misma plantilla se reducen a UNA fila
     * representante (la más antigua no hecha) que lleva el nº de días fallados; las tareas sueltas
     * (templateId == 0) se muestran individualmente. Entrada ya ordenada por startMillis ASC.
     */
    // Package-private (no private) para poder cubrirla con tests JVM — ver HomeViewModelCollapseTest.
    static List<CalendarEntry> collapseOverdue(List<CalendarEntry> entries) {
        List<CalendarEntry> result = new ArrayList<>();
        if (entries == null) {
            return result;
        }
        Map<Integer, CalendarEntry> firstByTemplate = new LinkedHashMap<>();
        Map<Integer, Integer> countByTemplate = new HashMap<>();
        for (CalendarEntry e : entries) {
            int templateId = e.getTemplateId();
            if (templateId == 0) {
                result.add(e); // tarea suelta atrasada: fila propia
                continue;
            }
            if (!firstByTemplate.containsKey(templateId)) {
                firstByTemplate.put(templateId, e);
            }
            Integer count = countByTemplate.get(templateId);
            countByTemplate.put(templateId, count == null ? 1 : count + 1);
        }
        for (Map.Entry<Integer, CalendarEntry> en : firstByTemplate.entrySet()) {
            CalendarEntry representative = en.getValue();
            representative.setSeriesMissedCount(countByTemplate.get(en.getKey()));
            result.add(representative);
        }
        Collections.sort(result,
                (a, b) -> Long.compare(a.getStartMillis(), b.getStartMillis()));
        return result;
    }

    /**
     * "Next up" (u13): el evento o recordatorio (no tareas: ya tienen su tarjeta) que empieza antes
     * a partir de {@code now}. null = nada en la ventana. Package-private para tests JVM.
     */
    static CalendarEntry pickNextUp(List<CalendarEntry> entries, long now) {
        CalendarEntry best = null;
        if (entries == null) {
            return null;
        }
        for (CalendarEntry entry : entries) {
            if (entry.getType() == AddEventActivity.TYPE_TASK || entry.getStartMillis() < now) {
                continue;
            }
            if (best == null || entry.getStartMillis() < best.getStartMillis()) {
                best = entry;
            }
        }
        return best;
    }

    private static LiveData<List<CalendarEntry>> emptyEntryList() {
        MutableLiveData<List<CalendarEntry>> empty = new MutableLiveData<>();
        empty.setValue(Collections.emptyList());
        return empty;
    }

    /**
     * Recalcula [startOfToday, endOfToday] y sólo re-dispara las queries si el día cambió --
     * la lista de hoy en sí ya se re-emite sola en cualquier inserción/actualización de
     * calendarEntry (LiveData de Room, auto-invalidada). Llamar desde onResume (main thread).
     */
    public void refreshToday() {
        long now = System.currentTimeMillis();
        nextUpRange.setValue(new long[]{now, now + 7 * DAY_MILLIS});
        if (!Boolean.TRUE.equals(everFocused.getValue())) {
            ioExecutor.execute(() -> everFocused.postValue(focusEventDao.countFocusBetween(0L, now) > 0));
        }
        long startOfToday = startOfTodayMillis();
        long[] current = todayRange.getValue();
        if (current != null && current[0] == startOfToday) {
            return;
        }
        long endOfToday = startOfToday + DAY_MILLIS - 1;
        todayRange.setValue(new long[]{startOfToday, endOfToday});
    }

    private void showOverdue() {
        List<CalendarEntry> shown = new ArrayList<>();
        List<CalendarEntry> all = overdueTasks.getValue();
        if (all != null) {
            for (CalendarEntry entry : all) {
                if (entry.getId() != hiddenOverdueId) shown.add(entry);
            }
        }
        overdueShown.setValue(shown);
    }

    /** La tarea que se ha puesto la siguiente tocando su fila (aguanta un cambio de modo); 0 = la primera sin hacer. */
    public int getChosenTaskId() {
        return chosenTaskId;
    }

    public void setChosenTaskId(int id) {
        chosenTaskId = id;
    }

    /** «Quitar» una atrasada: deja de verse ya, pero se retira al acabar el aviso con «Deshacer». */
    public void removeOverdue(@NonNull CalendarEntry entry) {
        confirmRemoval();
        removing = entry;
        hiddenOverdueId = entry.getId();
        showOverdue();
    }

    public void undoRemoval() {
        removing = null;
        hiddenOverdueId = 0;
        showOverdue();
    }

    /** Como {@link #confirmRemoval()}, pero solo si lo pendiente de retirar sigue siendo {@code entry}. */
    public void confirmRemoval(@NonNull CalendarEntry entry) {
        if (removing == entry) confirmRemoval();
    }

    /** Se acabó el tiempo de deshacer, o la pantalla se va. */
    public void confirmRemoval() {
        if (removing == null) return;
        // Sigue oculta: hasta que Room emita sin ella pasaría un instante a la vista.
        dismissSeries(removing);
        removing = null;
    }

    /**
     * u6 (Doherty): la fila ya cambió en pantalla (TodayTaskAdapter); el guardado espera a que la casilla
     * termine de dibujarse, para que la re-emisión de Room (que reordena la lista) no la corte.
     */
    static final long TASK_SAVE_DELAY_MILLIS = 400L;
    @Nullable private Handler mainHandler;
    // u6: la entrada escalonada de Home se ve una vez por fragment (no al volver de Focus).
    private boolean entranceShown;

    /** True the first time only: the screen plays its entrance (Motion.staggerIn) then. */
    public boolean consumeEntrance() {
        boolean first = !entranceShown;
        entranceShown = true;
        return first;
    }

    /** Marca/desmarca una tarea: la UI ya cambió; guarda tras {@link #TASK_SAVE_DELAY_MILLIS}. */
    public void setTaskDoneSoon(CalendarEntry entry, boolean done) {
        if (mainHandler == null) {
            mainHandler = new Handler(Looper.getMainLooper());
        }
        mainHandler.postDelayed(() -> setTaskDone(entry, done), TASK_SAVE_DELAY_MILLIS);
    }

    /** Llama a {@code onGone}, en el hilo principal, si la tarea {@code id} ya no está por hacer. */
    public void whenTaskGone(int id, @NonNull Runnable onGone) {
        if (mainHandler == null) {
            mainHandler = new Handler(Looper.getMainLooper());
        }
        Handler main = mainHandler;
        dbWriteExecutor.execute(() -> {
            if (isGone(calendarEntryDao.getEventById(id))) main.post(onGone);
        });
    }

    static boolean isGone(@Nullable CalendarEntry entry) {
        return entry == null || entry.isDone() || entry.isDismissed();
    }

    public void setTaskDone(CalendarEntry entry, boolean done) {
        dbWriteExecutor.execute(() -> {
            // Releer la fila en vez de mutar desde este hilo la instancia que el adapter
            // tiene bindeada en el main thread. No hace falta postValue: la LiveData de
            // Room re-emite sola al invalidarse la tabla.
            CalendarEntry fresh = calendarEntryDao.getEventById(entry.getId());
            if (fresh == null) {
                return;
            }
            // Solo con Pomodoro y sin los minutos: la casilla no la completa.
            if (done && PomodoroLock.isLocked(fresh, focusEventDao.sumAttributedMinutes(fresh.getId()))) {
                return;
            }
            CompletionStamp.apply(fresh, done, System.currentTimeMillis());
            calendarEntryDao.update(fresh);
            // Recordatorios: hecha -> fuera; desmarcada -> se reprograman los que sigan en el futuro.
            if (done) {
                eventReminderScheduler.cancelFor(fresh);
                taskDeadlineScheduler.cancel(fresh);
            } else if (!fresh.isTemplate()) {
                eventReminderScheduler.scheduleFor(fresh);
                taskDeadlineScheduler.schedule(fresh);
            }
        });
    }

    public void quickAddTask(String title, Calendar startDayAndHour, RepetitionSpec repetition,
                             int targetMinutes) {
        boolean repeats = repetition != null && repetition.repeats();
        CalendarEntry.EventBuilder builder = new CalendarEntry.EventBuilder()
                .setEventType(AddEventActivity.TYPE_TASK)  // build() no pone defaults (regla #4)
                .setEventTitle(title)
                .setEventStartDayAndHour(startDayAndHour)
                .setEventTargetMinutes(targetMinutes)
                .setEventIsDone(false);
        if (repeats) {
            // Tarea recurrente: se guarda como PLANTILLA; el materializador crea sus ocurrencias.
            builder.setEventRepetition(repetition.repetition)
                    .setEventRepetitionInterval(repetition.interval)
                    .setEventRepetitionDays(repetition.daysMask)
                    .setEventIsTemplate(true)
                    // La plantilla lleva el flag; las ocurrencias lo heredan en el materializador
                    // (spec recurrence-calendar-visibility).
                    .setEventHiddenInCalendar(repetition.hidesFromCalendar());
        }
        CalendarEntry task = builder.build();
        dbWriteExecutor.execute(() -> {
            long rowId = calendarEntryDao.insert(task);
            if (repeats) {
                new RecurrenceMaterializer(getApplication(), calendarEntryDao)
                        .materializeTemplate((int) rowId);
            }
        });
    }

    /**
     * Retira (sin borrar) una tarea atrasada desde Home (spec tasks-recurrence): si es una serie
     * recurrente, retira todas sus ocurrencias pasadas no hechas; si es una tarea suelta, sólo esa
     * fila. Los datos quedan en la BD para estadísticas/gráficas futuras.
     */
    public void dismissSeries(CalendarEntry entry) {
        final int entryId = entry.getId();
        final int templateId = entry.getTemplateId();
        dbWriteExecutor.execute(() -> {
            if (templateId != 0) {
                calendarEntryDao.dismissSeriesBefore(templateId, startOfTodayMillis());
            } else {
                CalendarEntry fresh = calendarEntryDao.getEventById(entryId);
                if (fresh != null) {
                    fresh.setDismissed(true);
                    calendarEntryDao.update(fresh);
                    eventReminderScheduler.cancelFor(fresh);
                    taskDeadlineScheduler.cancel(fresh);
                }
            }
        });
    }

    private static long startOfTodayMillis() {
        Calendar day = Calendar.getInstance();
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        return day.getTimeInMillis();
    }

    public LiveData<List<CalendarEntry>> getTodayTasks() {
        return todayTasksEnriched;
    }

    public LiveData<List<CalendarEntry>> getOverdueTasks() {
        return overdueShown;
    }

    /** false si aún no ha completado ninguna concentración; null hasta saberlo. */
    public LiveData<Boolean> getEverFocused() {
        return everFocused;
    }

    /** Proyectos no archivados, para el chip de proyecto de las filas de tareas (u13). */
    public LiveData<List<Project>> getProjects() {
        return projects;
    }

    /** Siguiente evento/recordatorio de los próximos 7 días; null si no hay (u13). */
    public LiveData<CalendarEntry> getNextUp() {
        return nextUp;
    }

    /** F4-u4: the single social snapshot, for "N friends studying now" — 03 §10. */
    public LiveData<SocialSnapshot> getSocialSnapshot() {
        return socialRepository.getSnapshot();
    }

    /** Nº de días con pomodoro de este mes, emitido sólo al completar el primero del día. */
    public LiveData<Integer> getFirstFocusOfDay() {
        return focusSessionRepository.getFirstFocusOfDay();
    }

    /** El fragment lo llama tras mostrar la celebración (evita re-disparo al volver a Home). */
    public void clearFirstFocusOfDay() {
        focusSessionRepository.clearFirstFocusOfDay();
    }

    // El texto del temporizador y el modo (concentración/descanso) ya no viven aquí: los pinta
    // HomeFragment desde FocusSessionViewModel.getUiState() (migración visual, u2).

    /** Persiste la configuración del pomodoro (el popup ya mutó la instancia en memoria). */
    public void updateConfiguration(Configuration config){
        dbWriteExecutor.execute(() -> configManager.updateConfiguration(config));
    }

    public LiveData<GreetingResolver.Greeting> getGreeting() {
        return greeting;
    }

    /** Guarda el nombre local (vacío lo borra) y refresca el saludo. */
    public void saveLocalName(String name) {
        String clean = name == null ? "" : name.trim();
        socialPrefs.saveLocalName(clean);
        localName.postValue(clean.isEmpty() ? null : clean);
    }

    /** Nombre local actual (null si no hay), para rellenar el diálogo. */
    public String getLocalName() {
        return localName.getValue();
    }

    /** F2-u8 / F5-u7: con perfil listo, solicitudes pendientes + avisos sin leer (solo importa si > 0); si no, BELL_LEGACY. */
    private void recomputeBell(@Nullable ProfileState state, @Nullable Integer pending, @Nullable Integer unread) {
        boolean hasProfile = state != null && state.status == ProfileState.Status.READY;
        int value = hasProfile ? InboxRows.bellCount(pending, unread) : BELL_LEGACY;
        if (!Integer.valueOf(value).equals(bellRequests.getValue())) {
            bellRequests.setValue(value);
        }
    }

    /** Campana de Home: solicitudes pendientes + avisos sin leer de la bandeja (F5-u7), o {@link #BELL_LEGACY}. */
    public LiveData<Integer> getBellRequests() {
        return bellRequests;
    }

    private void recomputeGreeting() {
        ProfileState state = profileState == null ? null : profileState.getValue();
        Profile profile = state != null && state.status == ProfileState.Status.READY ? state.profile : null;
        greeting.setValue(GreetingResolver.resolve(
                profile == null ? null : profile.displayName,
                profile == null ? 0 : profile.avatarColor,
                localName.getValue()));
    }

    public LiveData<String> getTodayFailsText() {return todayFailsText;}
    public LiveData<String> getTodayTimeStudiedText() {return todayTimeStudiedText;}

    // ioExecutor/dbWriteExecutor son los executors compartidos de la app (Hilt @Singleton) -- ya
    // no se cierran aquí; onCleared() no tiene nada más que liberar.
}