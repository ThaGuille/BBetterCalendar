package com.example.bbettercalendar.ui.calendar.detail;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.ViewModel;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.database.IoExecutor;
import com.example.bbettercalendar.devicecalendar.DeviceCalendarWriter;
import com.example.bbettercalendar.popups.RepetitionOptions;
import com.example.bbettercalendar.projects.Project;
import com.example.bbettercalendar.projects.ProjectDAO;
import com.example.bbettercalendar.projects.ProjectTasksRepository;

import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

/**
 * Detalle de una entrada propia del calendario (evento o tarea) para {@link CalendarItemSheet}.
 * Observa la fila con Room, así que marcarla, editarla o borrarla (desde aquí o desde otra pantalla)
 * repinta la hoja sola; lo que hay alrededor de la fila (la plantilla de su serie, el nombre de su
 * proyecto) se lee en el executor de IO y se publica con postValue (regla #3). Las escrituras van
 * por {@link ProjectTasksRepository}, que ya cancela alarmas y borra subtareas.
 */
@HiltViewModel
public class CalendarItemViewModel extends ViewModel {

    /** Lo que pinta la hoja. {@code entry == null}: la fila ya no existe (la hoja se cierra). */
    public static final class Detail {
        @Nullable public final CalendarEntry entry;
        /** La plantilla de su serie si sigue repitiendo; null si la tarea no es de ninguna serie viva. */
        @Nullable public final CalendarEntry series;
        @Nullable public final String projectName;

        Detail(@Nullable CalendarEntry entry, @Nullable CalendarEntry series, @Nullable String projectName) {
            this.entry = entry;
            this.series = series;
            this.projectName = projectName;
        }
    }

    private final CalendarEntryDAO dao;
    private final ProjectDAO projectDao;
    private final ProjectTasksRepository tasks;
    private final DeviceCalendarWriter phoneCalendar;
    private final ExecutorService executor;
    private MediatorLiveData<Detail> detail;
    private int entryId;
    // emitted: solo en el hilo principal (observer de Room). lastPosted: bajo postLock.
    private long emitted;
    private long lastPosted;
    private final Object postLock = new Object();

    @Inject
    public CalendarItemViewModel(CalendarEntryDAO dao, ProjectDAO projectDao,
                                 ProjectTasksRepository tasks, DeviceCalendarWriter phoneCalendar,
                                 @IoExecutor ExecutorService executor) {
        this.dao = dao;
        this.projectDao = projectDao;
        this.tasks = tasks;
        this.phoneCalendar = phoneCalendar;
        this.executor = executor;
    }

    /** El detalle vivo de la fila {@code id} (la primera llamada fija el id). */
    public LiveData<Detail> observe(int id) {
        if (detail == null) {
            entryId = id;
            MediatorLiveData<Detail> out = new MediatorLiveData<>();
            out.addSource(dao.observeEventById(id), entry -> {
                // Cada emisión toma su número; solo se publica la más reciente (el executor tiene
                // varios hilos: una lectura vieja que acaba tarde no pisa a una nueva).
                final long seq = ++emitted;
                executor.execute(() -> {
                    Detail built = build(entry);
                    synchronized (postLock) {
                        if (seq <= lastPosted) return;
                        lastPosted = seq;
                        out.postValue(built);
                    }
                });
            });
            detail = out;
        }
        return detail;
    }

    private Detail build(@Nullable CalendarEntry entry) {
        if (entry == null) return new Detail(null, null, null);
        CalendarEntry series = null;
        if (entry.getTemplateId() != 0) {
            CalendarEntry template = dao.getEventById(entry.getTemplateId());
            if (template != null && template.isTemplate()
                    && template.getRepetition() != RepetitionOptions.NONE) {
                series = template;
            }
        }
        String projectName = null;
        if (entry.getProjectId() != 0) {
            Project project = projectDao.getById(entry.getProjectId());
            if (project != null) projectName = project.name;
        }
        return new Detail(entry, series, projectName);
    }

    public void setDone(boolean done) {
        if (entryId != 0) tasks.setDone(entryId, done);
    }

    /** Borra solo esta entrada (con sus subtareas y alarmas) y, si se guardó en el móvil, su copia de allí. */
    public void delete() {
        if (entryId == 0) return;
        final int id = entryId;
        executor.execute(() -> {
            CalendarEntry entry = dao.getEventById(id);
            if (entry != null && entry.isExportedToPhone()) {
                phoneCalendar.delete(entry.getExternalEventId());
            }
            tasks.deleteTask(id);
        });
    }

    /** Borra esta ocurrencia y termina su serie desde ella. */
    public void deleteThisAndFollowing() {
        if (entryId != 0) tasks.deleteSeriesFrom(entryId);
    }
}
