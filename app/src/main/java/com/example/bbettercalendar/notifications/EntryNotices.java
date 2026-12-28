package com.example.bbettercalendar.notifications;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.notifications.task.TaskStartPolicy;
import com.example.bbettercalendar.projects.domain.TaskDraft;

import java.util.TimeZone;

/**
 * ¿Lo que se acaba de guardar va a avisar? Solo entonces tiene sentido pedir el permiso de avisos
 * ({@link PermissionGate#want}). Puro: no programa nada, eso lo hacen los schedulers.
 */
public final class EntryNotices {

    private EntryNotices() { }

    /** Una plantilla avisa por sus ocurrencias, aunque su propia fecha ya haya pasado. */
    public static boolean expects(CalendarEntry entry, long nowMillis, TimeZone zone) {
        if (entry == null || entry.isDone() || entry.isDismissed()) return false;
        boolean task = entry.getType() == AddEventActivity.TYPE_TASK;
        if (task && entry.getDeadlineMillis() > nowMillis) return true;
        if (!entry.isTemplate() && entry.getStartMillis() <= nowMillis) return false;
        if (anyTrue(entry.getNotifications())) return true;
        return task && TaskStartPolicy.hasTimeOfDay(entry.getStartMillis(), zone)
                && (entry.getDuration() > 0L || entry.getTargetMinutes() > 0);
    }

    public static boolean expects(TaskDraft draft, long nowMillis) {
        if (draft == null || draft.done) return false;
        if (draft.getDayStartMillis() == null || draft.getTimeOfDayMinutes() == null) return false;
        long start = draft.getDayStartMillis() + draft.getTimeOfDayMinutes() * 60_000L;
        if (draft.getRepeat() == TaskDraft.Repeat.NONE && start <= nowMillis) return false;
        return draft.getReminder() != TaskDraft.Reminder.NONE || draft.getDurationMinutes() > 0;
    }

    private static boolean anyTrue(boolean[] flags) {
        if (flags == null) return false;
        for (boolean f : flags) {
            if (f) return true;
        }
        return false;
    }
}
