package com.example.bbettercalendar.welcome;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.blocking.BlockingSettings;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.database.DbWriteExecutor;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.limits.LimitClocks;
import com.example.bbettercalendar.limits.data.LimitRulesRepository;
import com.example.bbettercalendar.notifications.AskReason;
import com.example.bbettercalendar.notifications.PermissionGate;
import com.example.bbettercalendar.notifications.task.TaskStartLauncher;
import com.example.bbettercalendar.projects.Callback;
import com.example.bbettercalendar.projects.MainThread;
import com.example.bbettercalendar.projects.Project;
import com.example.bbettercalendar.projects.ProjectDAO;
import com.example.bbettercalendar.projects.ProjectTasksRepository;
import com.example.bbettercalendar.projects.ProjectsRepository;
import com.example.bbettercalendar.projects.TaskSubtaskDAO;
import com.example.bbettercalendar.projects.domain.DateChoices;
import com.example.bbettercalendar.projects.domain.TaskDraft;
import com.example.bbettercalendar.ui.focus.TaskFocusRequest;
import com.example.bbettercalendar.ui.projects.editor.TaskEditorDrafts;
import com.example.bbettercalendar.usage.limits.UsageLimitChecker;
import com.example.bbettercalendar.usage.limits.UsageLimitScheduler;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * Lo que la bienvenida deja hecho de verdad: la primera sesión (una tarea normal, suelta o de un proyecto),
 * el límite de la app que más distrae y la cita de la siguiente. Se llama desde el hilo principal y
 * contesta en él.
 */
@Singleton
public class WelcomeSetup {

    /** Límite que se pone a la app elegida, en minutos al día. */
    public static final int LIMIT_MINUTES = 30;

    private static final long TODAY = 0L;
    private static final long KEEP_START = -1L;

    private final Context context;
    private final WelcomePrefs prefs;
    private final CalendarEntryDAO entryDao;
    private final TaskSubtaskDAO subtaskDao;
    private final ProjectDAO projectDao;
    private final ProjectTasksRepository tasks;
    private final ProjectsRepository projects;
    private final TaskStartLauncher launcher;
    private final PermissionGate permissionGate;
    private final LimitRulesRepository limits;
    private final UsageLimitChecker limitChecker;
    private final UsageLimitScheduler limitScheduler;
    private final MainThread mainThread;
    private final ExecutorService io;
    private final ExecutorService dbExecutor;

    @Inject
    public WelcomeSetup(@ApplicationContext Context context, WelcomePrefs prefs, CalendarEntryDAO entryDao,
                        TaskSubtaskDAO subtaskDao, ProjectDAO projectDao, ProjectTasksRepository tasks,
                        ProjectsRepository projects, TaskStartLauncher launcher, PermissionGate permissionGate,
                        LimitRulesRepository limits, UsageLimitChecker limitChecker,
                        UsageLimitScheduler limitScheduler, MainThread mainThread,
                        @IoExecutor ExecutorService io, @DbWriteExecutor ExecutorService dbExecutor) {
        this.context = context;
        this.prefs = prefs;
        this.entryDao = entryDao;
        this.subtaskDao = subtaskDao;
        this.projectDao = projectDao;
        this.tasks = tasks;
        this.projects = projects;
        this.launcher = launcher;
        this.permissionGate = permissionGate;
        this.limits = limits;
        this.limitChecker = limitChecker;
        this.limitScheduler = limitScheduler;
        this.mainThread = mainThread;
        this.io = io;
        this.dbExecutor = dbExecutor;
    }

    /**
     * Crea la tarea de hoy (o reutiliza la que quedó sin hacer) y la deja lista para Focus.
     *
     * @param project nombre del proyecto que quiere acabar, o null si es una tarea suelta
     */
    public void startSession(@NonNull String title, int minutes, @Nullable String project,
                             @NonNull Callback<TaskFocusRequest> ready) {
        prefs.setSessionProjectName(project);
        io.execute(() -> {
            Project known = project == null ? null : activeProject(prefs.sessionProjectId());
            if (project == null) {
                saveForNow(title, minutes, 0, id -> launcher.prepare(id, ready));
            } else if (known != null && project.equals(known.name)) {
                saveForNow(title, minutes, known.id, id -> launcher.prepare(id, ready));
            } else {
                projects.createProject(project, "", 0L, 0, Project.DEFAULT_ICON_KEY, 0, projectId ->
                        io.execute(() -> saveForNow(title, minutes, projectId, id -> launcher.prepare(id, ready))));
            }
        });
    }

    /** La siguiente sesión: lo mismo que la primera, a esa hora y con su aviso. */
    public void planNext(long startMillis) {
        prefs.planned();
        io.execute(() -> {
            book(startMillis);
            permissionGate.want(AskReason.NEXT_SESSION);
        });
    }

    /**
     * «Avísame a las 18:00»: la cita queda puesta al aceptarla, para la próxima vez que sean las 18:00. Así se
     * cumple aunque cierre la app, deje la sesión para luego o la corte.
     */
    public void bookNotice() {
        long when = SessionTimes.nextAt(prefs.hourMinutes(), System.currentTimeMillis(), TimeZone.getDefault());
        io.execute(() -> book(when));
    }

    /** «Sin avisos» después de haberlos aceptado: se quita la cita, si sigue como se dejó. */
    public void cancelNotice() {
        io.execute(() -> {
            CalendarEntry booked = appointment();
            prefs.setAppointment(0, 0L);
            if (booked != null) tasks.deleteTask(booked.getId());
        });
    }

    /** Cuándo avisa la cita, o null si no hay ninguna pendiente. */
    public void upcomingNotice(@NonNull Callback<Long> callback) {
        io.execute(() -> {
            CalendarEntry booked = appointment();
            Long when = booked == null ? null : booked.getStartMillis();
            mainThread.post(() -> callback.onResult(when));
        });
    }

    /** Límite diario para las apps elegidas, encendido desde ya. La que ya tenía el suyo lo conserva. */
    public void limitApps(@NonNull List<String> packages, @NonNull Runnable done) {
        dbExecutor.execute(() -> {
            BlockingSettings.setEnforcementEnabled(context, true);
            for (String pkg : packages) limits.startDailyLimit(pkg, LIMIT_MINUTES, LimitClocks.current());
            limitChecker.run();
            limitScheduler.arm();
            mainThread.post(done);
        });
    }

    // ---- hilo de E/S ----

    /** Pone la cita, o mueve la que ya había. */
    private void book(long when) {
        String title = prefs.sessionTitle();
        Project project = activeProject(prefs.sessionProjectId());
        save(appointment(), title == null ? defaultTitle() : title,
                prefs.sessionMinutes(), project == null ? 0 : project.id, when, id -> prefs.setAppointment(id, when));
    }

    /**
     * La tarea de la sesión de ahora: la cita, si es para hoy; si no, la que quedó sin hacer; si no, una nueva.
     * Una hora que aún no ha llegado se respeta: si corta la sesión, el aviso sigue en pie.
     */
    private void saveForNow(String title, int minutes, int projectId, Callback<Integer> saved) {
        long now = System.currentTimeMillis();
        CalendarEntry booked = appointment();
        CalendarEntry last = pending(prefs.sessionTaskId());
        CalendarEntry reused = null;
        if (booked != null && SessionTimes.isToday(booked.getStartMillis(), now, TimeZone.getDefault())) {
            reused = booked;
        } else if (last != null && last.getProjectId() == projectId && (last.getStartMillis() <= now
                || SessionTimes.isToday(last.getStartMillis(), now, TimeZone.getDefault()))) {
            reused = last;
        }
        long start = reused != null && reused.getStartMillis() > now ? KEEP_START : TODAY;
        // La cita de otro día se puso antes de elegir en qué: toma lo elegido, salvo que ya tenga nombre.
        boolean renames = booked != null && booked != reused && defaultTitle().equals(booked.getTitle());
        save(reused, title, minutes, projectId, start, id -> {
            prefs.setSession(id, title, minutes, projectId);
            if (renames) io.execute(() -> book(booked.getStartMillis()));
            saved.onResult(id);
        });
    }

    private String defaultTitle() {
        return context.getString(R.string.welcome_session_default);
    }

    /** La cita, si la persona no la ha hecho, movido ni borrado y aún no ha llegado. */
    @Nullable
    private CalendarEntry appointment() {
        CalendarEntry booked = pending(prefs.appointmentId());
        long at = prefs.appointmentAt();
        return booked != null && booked.getStartMillis() == at && at > System.currentTimeMillis() ? booked : null;
    }

    /** Una tarea sin hacer que se puede reescribir. Una que se repite no: guardarla sin su repetición borra la serie. */
    @Nullable
    private CalendarEntry pending(int taskId) {
        CalendarEntry task = taskId == 0 ? null : entryDao.getEventById(taskId);
        return task == null || task.isDone() || task.isDismissed() || task.isTemplate() || task.getTemplateId() != 0
                ? null : task;
    }

    /** @param start instante con aviso, {@link #TODAY} (hoy, sin hora) o {@link #KEEP_START} */
    private void save(@Nullable CalendarEntry reused, String title, int minutes, int projectId, long start,
                      Callback<Integer> saved) {
        ZoneId zone = ZoneId.systemDefault();
        long now = System.currentTimeMillis();
        long today = DateChoices.startOfToday(now, zone);
        TaskDraft draft = reused == null ? new TaskDraft(today)
                : TaskEditorDrafts.fromEntry(reused, subtaskDao.getByEntry(reused.getId()), now, zone, 0L);
        if (draft.projectId != projectId) draft.sectionId = 0; // las secciones son de cada proyecto
        draft.projectId = projectId;
        draft.title = title;
        draft.setDurationMinutes(minutes);
        draft.setPomodoro(true);
        if (start == TODAY) {
            draft.setDay(today);
            draft.setTime(null);
        } else if (start != KEEP_START) {
            draft.setDay(DateChoices.startOfToday(start, zone));
            draft.setTime(Instant.ofEpochMilli(start).atZone(zone).toLocalTime().toSecondOfDay() / 60);
            draft.setReminder(TaskDraft.Reminder.AT_TIME);
        }
        tasks.saveDraft(draft, saved);
    }

    @Nullable
    private Project activeProject(int projectId) {
        Project project = projectId == 0 ? null : projectDao.getById(projectId);
        return project != null && project.status == Project.STATUS_ACTIVE ? project : null;
    }
}
