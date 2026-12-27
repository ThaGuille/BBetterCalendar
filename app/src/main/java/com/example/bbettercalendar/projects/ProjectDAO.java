package com.example.bbettercalendar.projects;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface ProjectDAO {

    // Los extras de un evento del móvil no son una tarea del proyecto (CalendarEntryDAO.NOT_PHONE_EXTRAS).
    String PHONE_OK = "(calendarEntry.externalEventId = 0 OR calendarEntry.exportedToPhone = 1)";

    @Insert
    long insert(Project project);

    @Update
    void update(Project project);

    // Activos primero, más recientes primero dentro de cada status.
    @Query("SELECT * FROM project WHERE status != " + Project.STATUS_ARCHIVED
            + " ORDER BY status ASC, createdAtMillis DESC")
    LiveData<List<Project>> observeAll();

    // Mismo SELECT que observeAll() más los recuentos done/total resueltos con subqueries
    // correladas sobre calendarEntry, en la misma fila (spec repository-layer-consolidation, T2:
    // sustituye el Observer manual + recompute de ProjectsViewModel). Como la query referencia
    // project Y calendarEntry, el InvalidationTracker de Room la re-dispara ante una escritura en
    // cualquiera de las dos tablas -- ya no hace falta refresh()/onResume(). Predicados idénticos,
    // campo a campo, a getDoneItemCount/getTotalItemCount (sin filtro por type: eventos y
    // recordatorios de un proyecto también cuentan para el %, igual que antes).
    @Query("SELECT project.*, "
            + "(SELECT COUNT(*) FROM calendarEntry WHERE calendarEntry.projectId = project.id AND " + PHONE_OK + " "
            + "AND calendarEntry.isTemplate = 0 AND calendarEntry.isDismissed = 0 "
            + "AND calendarEntry.isDone = 1) AS doneCount, "
            + "(SELECT COUNT(*) FROM calendarEntry WHERE calendarEntry.projectId = project.id AND " + PHONE_OK + " "
            + "AND calendarEntry.isTemplate = 0 AND calendarEntry.isDismissed = 0) AS totalCount "
            + "FROM project WHERE status != " + Project.STATUS_ARCHIVED
            + " ORDER BY status ASC, createdAtMillis DESC")
    LiveData<List<ProjectWithCounts>> observeAllWithCounts();

    // rediseno-proyectos: selector de proyectos. Solo ACTIVE, filtrados por area (:areaId = 0 -> todas),
    // con hechas/total y lo del aviso de hoy (D-P05) en la misma fila. Referencia project y
    // calendarEntry, asi que Room la re-dispara con una escritura en cualquiera de las dos. Las
    // plantillas y las retiradas no cuentan. todayStart/tomorrowStart: inicio de hoy y de manana
    // (millis locales); vencen hoy o antes = startMillis en (0, tomorrowStart), atrasadas =
    // startMillis en (0, todayStart).
    @Query("SELECT project.*, "
            + "(SELECT COUNT(*) FROM calendarEntry WHERE calendarEntry.projectId = project.id AND " + PHONE_OK + " "
            + "AND calendarEntry.isTemplate = 0 AND calendarEntry.isDismissed = 0 "
            + "AND calendarEntry.isDone = 1) AS doneCount, "
            + "(SELECT COUNT(*) FROM calendarEntry WHERE calendarEntry.projectId = project.id AND " + PHONE_OK + " "
            + "AND calendarEntry.isTemplate = 0 AND calendarEntry.isDismissed = 0) AS totalCount, "
            + "(SELECT COUNT(*) FROM calendarEntry WHERE calendarEntry.projectId = project.id AND " + PHONE_OK + " "
            + "AND calendarEntry.isTemplate = 0 AND calendarEntry.isDismissed = 0 "
            + "AND calendarEntry.isDone = 0 AND calendarEntry.startMillis > 0 "
            + "AND calendarEntry.startMillis < :tomorrowStart) AS dueTodayCount, "
            + "(SELECT COUNT(*) FROM calendarEntry WHERE calendarEntry.projectId = project.id AND " + PHONE_OK + " "
            + "AND calendarEntry.isTemplate = 0 AND calendarEntry.isDismissed = 0 "
            + "AND calendarEntry.isDone = 0 AND calendarEntry.startMillis > 0 "
            + "AND calendarEntry.startMillis < :todayStart) AS lateCount "
            + "FROM project WHERE status = " + Project.STATUS_ACTIVE
            + " AND (:areaId = 0 OR project.areaId = :areaId)"
            + " ORDER BY createdAtMillis ASC, project.id ASC")
    LiveData<List<ProjectWithBadge>> observeActiveWithBadge(int areaId, long todayStart,
                                                            long tomorrowStart);

    @Query("SELECT * FROM project WHERE id = :id")
    Project getById(int id);

    // Deadlines pintados en el calendario (spec project-deadlines-progress): sólo proyectos
    // ACTIVE -- un proyecto completado con deadline futuro no debe seguir marcando el mes.
    // LiveData de Room: editar el deadline en Projects repinta el calendario sin refresh().
    @Query("SELECT * FROM project WHERE status = " + Project.STATUS_ACTIVE
            + " AND softDeadlineMillis BETWEEN :start AND :end"
            + " ORDER BY softDeadlineMillis ASC")
    LiveData<List<Project>> observeDeadlinesBetween(long start, long end);

    // Re-armado de alarmas tras un reinicio (BootReceiver): los deadlines ya pasados no se
    // reprograman (el core los descartaría igual, pero así no se recorren).
    @Query("SELECT * FROM project WHERE status = " + Project.STATUS_ACTIVE
            + " AND softDeadlineMillis > :now")
    List<Project> getActiveWithDeadlineAfter(long now);

    // Para ciclar colorIndex al crear un proyecto (ProjectListAdapter.ACCENT_COLORS).
    @Query("SELECT COUNT(*) FROM project")
    int getProjectCount();

    @Query("SELECT * FROM project WHERE id = :id")
    LiveData<Project> observeById(int id);

    // Borrado del proyecto en sí; el cascade sobre sus items vive en
    // CalendarEntryDAO.deleteItemsByProject (paso manual desde el ViewModel, decisión #3).
    @Query("DELETE FROM project WHERE id = :id")
    void deleteById(int id);
}
