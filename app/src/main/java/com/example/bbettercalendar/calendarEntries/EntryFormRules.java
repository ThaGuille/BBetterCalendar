package com.example.bbettercalendar.calendarEntries;

import com.example.bbettercalendar.projects.domain.TaskDraft;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Reglas puras del formulario de evento / tarea del Calendario ({@link AddEventActivity}), sin
 * Android: la hora con la que nace una entrada, a qué hora de su día se guarda una fecha límite, las
 * duraciones que ofrece y cómo se conservan al editar los avisos que el formulario no enseña.
 */
public final class EntryFormRules {

    /** Duraciones rápidas de una tarea, en minutos: las del temporizador de Focus. 0 = ninguna. */
    public static final int[] DURATION_PRESETS = {0, 25, 50, 90, 120};
    /** Tope de «Otra» duración. */
    public static final int MAX_DURATION_MINUTES = 23 * 60 + 59;

    /** Hora con la que nace una entrada creada para un día que no es hoy. */
    static final int DEFAULT_HOUR = 9;
    /** Una fecha límite se guarda al final de su día: vence cuando el día acaba. */
    public static final int DEADLINE_HOUR = 23;
    public static final int DEADLINE_MINUTE = 59;

    private EntryFormRules() { }

    /**
     * El inicio con el que nace una entrada. {@code preselectedMillis <= 0} (alta sin día elegido):
     * ahora mismo. Con un día elegido en el calendario llega su medianoche, que no es una hora que
     * nadie quiera: si ese día es hoy, la próxima hora en punto (sin pasar de las 23:00); si es otro
     * día, las 9:00. Un instante que ya trae hora se respeta.
     */
    public static long defaultStart(long preselectedMillis, long nowMillis, TimeZone zone) {
        Calendar now = Calendar.getInstance(zone);
        now.setTimeInMillis(nowMillis);
        now.set(Calendar.SECOND, 0);
        now.set(Calendar.MILLISECOND, 0);
        if (preselectedMillis <= 0L) return now.getTimeInMillis();

        Calendar start = Calendar.getInstance(zone);
        start.setTimeInMillis(preselectedMillis);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        if (start.get(Calendar.HOUR_OF_DAY) != 0 || start.get(Calendar.MINUTE) != 0) {
            return start.getTimeInMillis();
        }
        boolean today = start.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                && start.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR);
        start.set(Calendar.HOUR_OF_DAY, today ? Math.min(23, now.get(Calendar.HOUR_OF_DAY) + 1) : DEFAULT_HOUR);
        return start.getTimeInMillis();
    }

    /** Las 00:00 (local) del día de {@code anyMillisOfDay}: una tarea con día y sin hora. */
    public static long startOfDay(long anyMillisOfDay, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(anyMillisOfDay);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /**
     * El inicio de una tarea con día y sin hora: si lleva algún aviso, las 17:00 de ese día (la regla
     * de {@link TaskDraft}); si no, tal cual. Medianoche no es una hora desde la que avisar.
     */
    public static long startWithReminder(long startMillis, boolean[] notifications, TimeZone zone) {
        boolean any = false;
        for (int i = 0; notifications != null && i < notifications.length; i++) any |= notifications[i];
        if (!any) return startMillis;
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(startOfDay(startMillis, zone));
        c.set(Calendar.HOUR_OF_DAY, TaskDraft.DEFAULT_REMINDER_TIME_MINUTES / 60);
        c.set(Calendar.MINUTE, TaskDraft.DEFAULT_REMINDER_TIME_MINUTES % 60);
        return c.getTimeInMillis();
    }

    /** Las 23:59 del día (local) al que pertenece {@code anyMillisOfDay}: así se guarda una fecha límite. */
    public static long deadlineOfDay(long anyMillisOfDay, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(anyMillisOfDay);
        c.set(Calendar.HOUR_OF_DAY, DEADLINE_HOUR);
        c.set(Calendar.MINUTE, DEADLINE_MINUTE);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** True cuando {@code minutes} es una de las duraciones rápidas (incluida «ninguna»). */
    public static boolean isDurationPreset(int minutes) {
        for (int preset : DURATION_PRESETS) {
            if (preset == minutes) return true;
        }
        return false;
    }

    /** Minutos de una duración guardada en milisegundos (nunca negativa). */
    public static int durationMinutes(long durationMillis) {
        return (int) Math.max(0L, durationMillis / 60_000L);
    }

    /**
     * Los avisos que se guardan al editar: los que marca el formulario (sus 7 offsets) y, intactos, los
     * slots que el formulario no enseña (el «A la hora» de las tareas de proyecto, índice 7).
     */
    public static boolean[] mergeNotifications(boolean[] form, boolean[] existing) {
        int formLength = form == null ? 0 : form.length;
        int length = Math.max(formLength, existing == null ? 0 : existing.length);
        boolean[] out = new boolean[length];
        for (int i = 0; i < length; i++) {
            out[i] = i < formLength ? form[i] : existing[i];
        }
        return out;
    }
}
