package com.example.bbettercalendar.projects;

import androidx.annotation.Nullable;

import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.CalendarEntryDAO;
import com.example.bbettercalendar.notifications.event.EventReminderScheduler;
import com.example.bbettercalendar.notifications.task.TaskDeadlineScheduler;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Alarmas de una tarea (de un proyecto o suelta): los recordatorios (reutilizan
 * {@link EventReminderScheduler}, asi funcionan los de las tareas), el aviso de empezar
 * ({@link TaskStartAlarm}) y los avisos de su fecha limite ({@link TaskDeadlineScheduler}, DB v18).
 * Es sincrona: la llaman los repositorios y el formulario del Calendario desde un executor, nunca
 * desde el hilo principal.
 */
@Singleton
public class TaskAlarms {

    private final EventReminderScheduler reminders;
    private final TaskStartAlarm startAlarm;
    private final CalendarEntryDAO calendarEntryDao;
    @Nullable private final TaskDeadlineScheduler deadlines;

    @Inject
    public TaskAlarms(EventReminderScheduler reminders, TaskStartAlarm startAlarm,
                      CalendarEntryDAO calendarEntryDao, TaskDeadlineScheduler deadlines) {
        this.reminders = reminders;
        this.startAlarm = startAlarm;
        this.calendarEntryDao = calendarEntryDao;
        this.deadlines = deadlines;
    }

    /** Sin avisos de fecha limite (tests JVM de lo demas). */
    public TaskAlarms(EventReminderScheduler reminders, TaskStartAlarm startAlarm,
                      CalendarEntryDAO calendarEntryDao) {
        this(reminders, startAlarm, calendarEntryDao, null);
    }

    /** Cancela y vuelve a programar (una tarea hecha, plantilla o retirada solo se cancela). */
    public void onTaskSaved(CalendarEntry entry) {
        if (entry == null) return;
        reminders.cancelFor(entry);
        startAlarm.cancel(entry);
        if (deadlines != null) deadlines.cancel(entry);
        if (entry.isDone() || entry.isTemplate() || entry.isDismissed()) return;
        reminders.scheduleFor(entry);
        startAlarm.schedule(entry);
        if (deadlines != null) deadlines.schedule(entry);
    }

    /** Tarea hecha o borrada: fuera todas sus alarmas. */
    public void onTaskClosed(CalendarEntry entry) {
        if (entry == null) return;
        reminders.cancelFor(entry);
        startAlarm.cancel(entry);
        if (deadlines != null) deadlines.cancel(entry);
    }

    /** Proyecto archivado o completado: fuera las alarmas de todas sus tareas. */
    public void onProjectClosed(int projectId) {
        List<CalendarEntry> entries = calendarEntryDao.getItemsByProjectNow(projectId);
        if (entries == null) return;
        for (CalendarEntry entry : entries) {
            onTaskClosed(entry);
        }
    }

    /** Proyecto desarchivado o reabierto: se rearman las alarmas de sus tareas pendientes. */
    public void onProjectReopened(int projectId) {
        List<CalendarEntry> entries = calendarEntryDao.getItemsByProjectNow(projectId);
        if (entries == null) return;
        for (CalendarEntry entry : entries) {
            onTaskSaved(entry);
        }
    }
}
