package com.example.bbettercalendar.projects;

import androidx.lifecycle.LiveData;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.database.DbWriteExecutor;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarWriter;
import com.example.bbettercalendar.notifications.project.ProjectDeadlineScheduler;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;
import javax.inject.Singleton;

// Repositorio de proyectos (tranche T2, spec repository-layer-consolidation, finding F3): antes
// ProjectsViewModel observaba projectDao.observeAll() con un Observer manual y recalculaba los
// recuentos done/total en el executor, porque projectDao.observeAll() sólo se invalida cuando
// cambia la tabla project (nunca por una escritura en calendarEntry). observeAllWithCounts()
// resuelve el % con una única query que referencia ambas tablas, así que Room ya se encarga solo
// de la invalidación -- ver data-model.md para el detalle de por qué esto es un fix estructural y
// no el mismo "lag del InvalidationTracker" que Calendar/Home.
//
// rediseno-proyectos: crear con su primera sección, editar, archivar/completar y borrar un proyecto.
// Toda escritura va en @DbWriteExecutor; el resultado de crear vuelve por Callback en el hilo principal.
@Singleton
public class ProjectsRepository {

    private final ProjectDAO projectDao;
    private final ProjectSectionDAO sectionDao;
    private final CalendarEntryDAO calendarEntryDao;
    private final TaskSubtaskDAO subtaskDao;
    private final ProjectDeadlineScheduler deadlineScheduler;
    private final TaskAlarms taskAlarms;
    private final ProjectLifecycle lifecycle;
    private final TransactionRunner transaction;
    private final MainThread mainThread;
    private final TagSeeds.Names names;
    private final DeviceCalendarWriter phoneCalendar;
    private final ExecutorService dbWriteExecutor;

    @Inject
    public ProjectsRepository(ProjectDAO projectDao, ProjectSectionDAO sectionDao,
                              CalendarEntryDAO calendarEntryDao, TaskSubtaskDAO subtaskDao,
                              ProjectDeadlineScheduler deadlineScheduler, TaskAlarms taskAlarms,
                              ProjectLifecycle lifecycle,
                              TransactionRunner transaction, MainThread mainThread,
                              TagSeeds.Names names,
                              DeviceCalendarWriter phoneCalendar,
                              @DbWriteExecutor ExecutorService dbWriteExecutor) {
        this.projectDao = projectDao;
        this.sectionDao = sectionDao;
        this.calendarEntryDao = calendarEntryDao;
        this.subtaskDao = subtaskDao;
        this.deadlineScheduler = deadlineScheduler;
        this.taskAlarms = taskAlarms;
        this.lifecycle = lifecycle;
        this.transaction = transaction;
        this.mainThread = mainThread;
        this.names = names;
        this.phoneCalendar = phoneCalendar;
        this.dbWriteExecutor = dbWriteExecutor;
    }

    /** Entrega del proyecto (0 = sin ella), leida fuera del hilo principal; llega en el hilo principal. */
    public void loadDeadline(int projectId, Callback<Long> callback) {
        dbWriteExecutor.execute(() -> {
            Project project = projectDao.getById(projectId);
            long deadline = project == null ? 0L : project.softDeadlineMillis;
            mainThread.post(() -> callback.onResult(deadline));
        });
    }

    public LiveData<List<ProjectWithCounts>> observeAllWithCounts() {
        return projectDao.observeAllWithCounts();
    }

    /**
     * Proyectos ACTIVE del selector, con hechas/total y lo que necesita el aviso de hoy. {@code
     * areaId} 0 = todas las areas. "Hoy" se fija al llamar: quien observe tras medianoche vuelve a llamar.
     */
    public LiveData<List<ProjectWithBadge>> observeActiveProjects(int areaId) {
        long[] bounds = dayBounds(System.currentTimeMillis(), ZoneId.systemDefault());
        return projectDao.observeActiveWithBadge(areaId, bounds[0], bounds[1]);
    }

    /**
     * Limites del dia local que contiene {@code nowMillis}: {start of day, start of next day} (F8). Pura: el
     * dia de 23 o 25 horas (cambio de hora) sale bien porque el final es el inicio del dia siguiente.
     */
    public static long[] dayBounds(long nowMillis, ZoneId zone) {
        LocalDate day = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate();
        return new long[]{
                day.atStartOfDay(zone).toInstant().toEpochMilli(),
                day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()};
    }

    /** Carga un proyecto para el formulario de edicion; {@code callback} lo recibe (o null) en el hilo principal. */
    public void loadProject(int projectId, Callback<Project> callback) {
        dbWriteExecutor.execute(() -> {
            Project project = projectDao.getById(projectId);
            mainThread.post(() -> callback.onResult(project));
        });
    }

    /** Cuantos proyectos hay (el formulario de alta elige el color siguiente del ciclo con este numero). */
    public void countProjects(Callback<Integer> callback) {
        dbWriteExecutor.execute(() -> {
            int count = projectDao.getProjectCount();
            mainThread.post(() -> callback.onResult(count));
        });
    }

    /** Alta sencilla (color por rotacion, icono por defecto, sin area): CreateProjectDialog. */
    public void createProject(String name, String notes, long softDeadlineMillis) {
        dbWriteExecutor.execute(() -> insertProject(name, notes, softDeadlineMillis,
                projectDao.getProjectCount(), Project.DEFAULT_ICON_KEY, 0, null));
    }

    /**
     * Crea un proyecto ACTIVE y su primera seccion (Tareas / Tareas, en el idioma del movil) en la
     * posicion 0, en una sola transaccion, y programa los avisos de su entrega. {@code callback}
     * (puede ser null) recibe el id nuevo en el hilo principal.
     */
    public void createProject(String name, String notes, long softDeadlineMillis, int colorIndex,
                              String iconKey, int areaId, Callback<Integer> callback) {
        dbWriteExecutor.execute(() -> insertProject(name, notes, softDeadlineMillis, colorIndex,
                iconKey, areaId, callback));
    }

    private void insertProject(String name, String notes, long softDeadlineMillis, int colorIndex,
                               String iconKey, int areaId, Callback<Integer> callback) {
        Project project = new Project();
        project.name = name;
        project.notes = notes;
        project.status = Project.STATUS_ACTIVE;
        project.softDeadlineMillis = softDeadlineMillis;
        project.colorIndex = colorIndex;
        project.iconKey = iconKey == null ? Project.DEFAULT_ICON_KEY : iconKey;
        project.areaId = areaId;
        project.createdAtMillis = System.currentTimeMillis();
        String sectionName = TagSeeds.sectionName(names);
        transaction.run(() -> {
            project.id = (int) projectDao.insert(project);
            sectionDao.insert(new ProjectSection(project.id, sectionName, 0));
        });
        // Un proyecto puede nacer ya con deadline: las alarmas se programan aqui mismo.
        deadlineScheduler.scheduleFor(project);
        if (callback != null) {
            int id = project.id;
            mainThread.post(() -> callback.onResult(id));
        }
    }

    /** Guarda los datos editables del proyecto y reprograma los avisos de su entrega. */
    public void updateProject(int projectId, String name, String notes, long softDeadlineMillis,
                              int colorIndex, String iconKey, int areaId) {
        dbWriteExecutor.execute(() -> {
            Project fresh = projectDao.getById(projectId);
            if (fresh == null) return;
            fresh.name = name;
            fresh.notes = notes;
            fresh.softDeadlineMillis = softDeadlineMillis;
            fresh.colorIndex = colorIndex;
            fresh.iconKey = iconKey == null ? Project.DEFAULT_ICON_KEY : iconKey;
            fresh.areaId = areaId;
            projectDao.update(fresh);
            // Cancelar SIEMPRE antes de reprogramar: las alarmas del deadline anterior seguirian armadas.
            deadlineScheduler.cancelFor(projectId);
            deadlineScheduler.scheduleFor(fresh);
        });
    }

    public void archive(int projectId) {
        close(projectId, Project.STATUS_ARCHIVED);
    }

    public void complete(int projectId) {
        close(projectId, Project.STATUS_COMPLETED);
    }

    public void unarchive(int projectId) {
        reopenWith(projectId);
    }

    public void reopen(int projectId) {
        reopenWith(projectId);
    }

    // Archivar o completar: cambia el status (nunca borra filas), apaga todos los avisos del proyecto y
    // corta sus series (ProjectLifecycle, spec 3.8).
    private void close(int projectId, int status) {
        dbWriteExecutor.execute(() -> {
            Project fresh = projectDao.getById(projectId);
            if (fresh == null) return;
            long now = System.currentTimeMillis();
            fresh.status = status;
            if (status == Project.STATUS_COMPLETED) {
                fresh.completedAtMillis = now;
            }
            projectDao.update(fresh);
            deadlineScheduler.cancelFor(projectId);
            lifecycle.onProjectClosed(projectId, now);
        });
    }

    private void reopenWith(int projectId) {
        dbWriteExecutor.execute(() -> {
            Project fresh = projectDao.getById(projectId);
            if (fresh == null) return;
            fresh.status = Project.STATUS_ACTIVE;
            fresh.completedAtMillis = 0L;
            projectDao.update(fresh);
            deadlineScheduler.scheduleFor(fresh);
            // Con el status ya ACTIVE: el materializador vuelve a rellenar sus series desde ahora.
            lifecycle.onProjectReopened(projectId, System.currentTimeMillis());
        });
    }

    /**
     * Borra de verdad el proyecto, sus secciones, sus tareas y las subtareas de estas, y cancela sus
     * alarmas. La pantalla lo llama solo cuando termina su ventana de Deshacer (D-P17).
     */
    public void deleteProject(int projectId) {
        dbWriteExecutor.execute(() -> {
            List<CalendarEntry> doomed = calendarEntryDao.getItemsByProjectNow(projectId);
            // Las alarmas se cancelan antes de que las filas desaparezcan.
            if (doomed != null) {
                for (CalendarEntry task : doomed) {
                    taskAlarms.onTaskClosed(task);
                    phoneCalendar.delete(task); // su copia en el calendario del móvil, si la tiene
                }
            }
            transaction.run(() -> {
                if (doomed != null) {
                    for (CalendarEntry task : doomed) {
                        subtaskDao.deleteByEntry(task.getId());
                    }
                }
                calendarEntryDao.deleteItemsByProject(projectId);
                calendarEntryDao.detachPhoneExtrasFromProject(projectId);
                sectionDao.deleteByProject(projectId);
                projectDao.deleteById(projectId);
            });
            deadlineScheduler.cancelFor(projectId);
        });
    }
}
