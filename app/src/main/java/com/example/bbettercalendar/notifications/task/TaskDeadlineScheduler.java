package com.example.bbettercalendar.notifications.task;

import android.app.AlarmManager;
import android.content.Context;

import com.example.bbettercalendar.R;
import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.EntryFormRules;
import com.example.bbettercalendar.notifications.event.AlarmReminderCore;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * Cuarto cliente de {@link AlarmReminderCore}: avisos de la fecha límite de una tarea
 * ({@code CalendarEntry.deadlineMillis}, DB v18), como los de los proyectos
 * ({@code ProjectDeadlineScheduler}) pero a escala de tarea: la víspera y el mismo día, los dos a
 * las 9:00. La fecha límite se guarda a las 23:59 de su día ({@link EntryFormRules#deadlineOfDay}), así que
 * los offsets se miden desde ahí. Siempre se llama desde un executor.
 *
 * <p>Ids propios, disjuntos del resto (ver TaskStartIds y NotificationIds): request codes y
 * notificaciones en {@code 9_000_000 + entryId * 10 + offsetIndex}.
 */
@Singleton
public class TaskDeadlineScheduler {

    public static final String EXTRA_ENTRY_ID = "task_deadline_entry_id";
    public static final String EXTRA_OFFSET_INDEX = "task_deadline_offset_index";

    /** Hora local de los avisos. */
    static final int NOTIFY_HOUR = 9;

    private static final long HOUR = 60L * 60_000L;
    private static final long SAME_DAY_OFFSET =
            (EntryFormRules.DEADLINE_HOUR - NOTIFY_HOUR) * HOUR + EntryFormRules.DEADLINE_MINUTE * 60_000L;

    /**
     * Offsets antes de la fecha límite, de mayor a menor (el receiver usa el siguiente como suelo de
     * la ventana de cada alarma, igual que ProjectDeadlineReceiver): víspera a las 9:00 y el día a
     * las 9:00.
     */
    public static final long[] OFFSET_MILLIS = {
            SAME_DAY_OFFSET + 24L * HOUR,
            SAME_DAY_OFFSET
    };

    private static final int[] BODY_RES_IDS = {
            R.string.notif_task_deadline_body_tomorrow,
            R.string.notif_task_deadline_body_today
    };

    private static final boolean[] ALL_ENABLED = {true, true};

    static final int ID_BASE = 9_000_000;

    private static final AlarmReminderCore.IntentPopulator EXTRAS =
            (intent, entityId, offsetIndex) -> {
                intent.putExtra(EXTRA_ENTRY_ID, entityId);
                intent.putExtra(EXTRA_OFFSET_INDEX, offsetIndex);
            };

    private final AlarmReminderCore core;

    @Inject
    public TaskDeadlineScheduler(@ApplicationContext Context context, AlarmManager alarmManager) {
        this.core = new AlarmReminderCore(context, alarmManager, TaskDeadlineReceiver.class,
                TaskDeadlineScheduler::requestCodeFor);
    }

    public static int requestCodeFor(int entryId, int offsetIndex) {
        return ID_BASE + entryId * 10 + offsetIndex;
    }

    public static int notificationIdFor(int entryId, int offsetIndex) {
        return ID_BASE + entryId * 10 + offsetIndex;
    }

    public static int bodyResFor(int offsetIndex) {
        if (offsetIndex < 0 || offsetIndex >= BODY_RES_IDS.length) return BODY_RES_IDS[0];
        return BODY_RES_IDS[offsetIndex];
    }

    /** Solo una tarea viva (sin hacer, no plantilla, no retirada) con fecha límite recibe avisos. */
    public static boolean isEligible(CalendarEntry entry) {
        return entry != null && entry.getType() == AddEventActivity.TYPE_TASK
                && entry.getDeadlineMillis() > 0L && !entry.isDone() && !entry.isTemplate()
                && !entry.isDismissed();
    }

    /** El core descarta por su cuenta los offsets cuyo disparo ya pasó. */
    public void schedule(CalendarEntry entry) {
        if (!isEligible(entry)) return;
        core.schedule(entry.getId(), ALL_ENABLED, OFFSET_MILLIS, entry.getDeadlineMillis(), EXTRAS);
    }

    public void cancel(CalendarEntry entry) {
        if (entry == null) return;
        core.cancel(entry.getId(), OFFSET_MILLIS.length, EXTRAS);
        core.cancelPosted(OFFSET_MILLIS.length, i -> notificationIdFor(entry.getId(), i));
    }
}
