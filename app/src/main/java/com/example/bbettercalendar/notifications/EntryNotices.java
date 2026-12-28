package com.example.bbettercalendar.notifications;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.notifications.task.TaskDeadlineScheduler;
import com.example.bbettercalendar.notifications.task.TaskStartPolicy;
import com.example.bbettercalendar.projects.domain.TaskDraft;

import java.util.TimeZone;

/**
 * ¿Lo que se acaba de guardar va a avisar? Solo entonces tiene sentido pedir el permiso de avisos
 * ({@link PermissionGate#want}). Puro: no programa nada, eso lo hacen los schedulers.
 */
public final class EntryNotices {

    private EntryNotices() { }

    /**
     * Solo cuenta un aviso que vaya a sonar después de ahora, con las mismas cuentas que los schedulers.
     * Una plantilla avisa por sus ocurrencias, aunque su propia fecha ya haya pasado.
     */
    public static boolean expects(CalendarEntry entry, long nowMillis, TimeZone zone) {
        if (entry == null || entry.isDone() || entry.isDismissed()) return false;
        if (TaskDeadlineScheduler.isEligible(entry) && anyAhead(TaskDeadlineScheduler.OFFSET_MILLIS,
                null, entry.getDeadlineMillis(), nowMillis)) return true;
        boolean template = entry.isTemplate();
        long start = entry.getStartMillis();
        boolean[] flags = entry.getNotifications();
        if (flags != null && anyAhead(NotificationOffsets.OFFSET_MILLIS, flags,
                template ? Long.MAX_VALUE : start, nowMillis)) return true;
        return entry.getType() == AddEventActivity.TYPE_TASK
                && (template || TaskStartPolicy.triggerMillis(start) > nowMillis)
                && startNotice(TaskStartPolicy.hasTimeOfDay(start, zone), entry.getDuration(),
                entry.getTargetMinutes(), entry.getProjectId(), flags);
    }

    public static boolean expects(TaskDraft draft, long nowMillis) {
        if (draft == null || draft.done) return false;
        if (draft.getDayStartMillis() == null || draft.getTimeOfDayMinutes() == null) return false;
        long start = draft.getDayStartMillis() + draft.getTimeOfDayMinutes() * 60_000L;
        boolean series = draft.getRepeat() != TaskDraft.Repeat.NONE;
        boolean[] flags = draft.toNotificationFlags();
        if (anyAhead(NotificationOffsets.OFFSET_MILLIS, flags,
                series ? Long.MAX_VALUE : start, nowMillis)) return true;
        return (series || TaskStartPolicy.triggerMillis(start) > nowMillis)
                && startNotice(draft.getTimeOfDayMinutes() != 0, draft.durationMillis(),
                draft.targetMinutes(), draft.projectId, flags);
    }

    /** Las mismas cuentas que TaskStartReceiver: tareas de proyecto y sueltas «A la hora». */
    private static boolean startNotice(boolean hasTime, long durationMillis, int targetMinutes,
                                       long projectId, boolean[] flags) {
        boolean atTime = TaskDraft.hasAtTimeFlag(flags);
        return TaskStartPolicy.isEligible(hasTime, durationMillis, targetMinutes, false, false, false,
                TaskStartPolicy.isOwnerActive((int) projectId, true, atTime), atTime);
    }

    /** ¿Queda algún disparo (ancla - offset) por delante? enabled null = todos. */
    private static boolean anyAhead(long[] offsets, boolean[] enabled, long anchorMillis, long nowMillis) {
        int count = enabled == null ? offsets.length : Math.min(enabled.length, offsets.length);
        for (int i = 0; i < count; i++) {
            if ((enabled == null || enabled[i]) && anchorMillis - offsets[i] > nowMillis) return true;
        }
        return false;
    }
}
