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
import com.example.bbettercalendar.notifications.PermissionHelper;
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
                save(title, minutes, 0, 0L, id -> launcher.prepare(id, ready));
            } else if (known != null && project.equals(known.name)) {
                save(title, minutes, known.id, 0L, id -> launcher.prepare(id, ready));
            } else {
                projects.createProject(project, "", 0L, 0, Project.DEFAULT_ICON_KEY, 0, projectId ->
                        io.execute(() -> save(title, minutes, projectId, 0L, id -> launcher.prepare(id, ready))));
            }
        });
    }

    /** La siguiente sesión: lo mismo que la primera, a esa hora y con su aviso. */
    public void planNext(long startMillis) {
        prefs.planned();
        io.execute(() -> {
            schedule(startMillis);
            permissionGate.want(AskReason.NEXT_SESSION);
        });
    }

    /**
     * «Avísame a las 18:00» se cumple aunque deje la primera sesión para luego o la corte: la tarea pasa a
     * la próxima vez que sean las 18:00. Una sola vez.
     *
     * @param scheduled recibe el instante, o null si no había pedido el aviso
     */
    public void keepAppointment(@NonNull Callback<Long> scheduled) {
        if (!prefs.wantsNotice() || !PermissionHelper.notificationsGranted(context)) {
            scheduled.onResult(null);
            return;
        }
        prefs.setWantsNotice(false);
        long when = SessionTimes.nextAt(prefs.hourMinutes(), System.currentTimeMillis(), TimeZone.getDefault());
        io.execute(() -> {
            schedule(when);
            mainThread.post(() -> scheduled.onResult(when));
        });
    }

    /** Límite diario para las apps elegidas, encendido desde ya. */
    public void limitApps(@NonNull List<String> packages, @NonNull Runnable done) {
        dbExecutor.execute(() -> {
            BlockingSettings.setEnforcementEnabled(context, true);
            for (String pkg : packages) limits.saveDailyLimit(pkg, LIMIT_MINUTES, LimitClocks.current());
            limitChecker.run();
            limitScheduler.arm();
            mainThread.post(done);
        });
    }

    // ---- hilo de E/S ----

    private void schedule(long startMillis) {
        String title = prefs.sessionTitle();
        Project project = activeProject(prefs.sessionProjectId());
        save(title == null ? context.getString(R.string.welcome_session_default) : title, prefs.sessionMinutes(),
                project == null ? 0 : project.id, startMillis, id -> { });
    }

    /** @param startMillis 0 = hoy, sin hora ni aviso */
    private void save(String title, int minutes, int projectId, long startMillis, Callback<Integer> saved) {
        ZoneId zone = ZoneId.systemDefault();
        long now = System.currentTimeMillis();
        long today = DateChoices.startOfToday(now, zone);
        CalendarEntry last = prefs.sessionTaskId() == 0 ? null : entryDao.getEventById(prefs.sessionTaskId());
        boolean reuse = last != null && !last.isDone() && !last.isDismissed() && last.getProjectId() == projectId;
        TaskDraft draft = reuse
                ? TaskEditorDrafts.fromEntry(last, subtaskDao.getByEntry(last.getId()), now, zone, 0L)
                : new TaskDraft(today);
        draft.projectId = projectId;
        draft.title = title;
        draft.setDurationMinutes(minutes);
        draft.setPomodoro(true);
        if (startMillis == 0L) {
            draft.setDay(today);
            draft.setTime(null);
        } else {
            long day = DateChoices.startOfToday(startMillis, zone);
            int minuteOfDay = Instant.ofEpochMilli(startMillis).atZone(zone).toLocalTime().toSecondOfDay() / 60;
            draft.setDay(day);
            draft.setTime(minuteOfDay);
            draft.setReminder(TaskDraft.Reminder.AT_TIME);
        }
        tasks.saveDraft(draft, id -> {
            prefs.setSession(id, title, minutes, projectId);
            saved.onResult(id);
        });
    }

    @Nullable
    private Project activeProject(int projectId) {
        Project project = projectId == 0 ? null : projectDao.getById(projectId);
        return project != null && project.status == Project.STATUS_ACTIVE ? project : null;
    }
}
