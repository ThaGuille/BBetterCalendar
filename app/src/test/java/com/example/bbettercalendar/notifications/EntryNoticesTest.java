package com.example.bbettercalendar.notifications;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.projects.domain.TaskDraft;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** Solo lo que va a avisar hace que se ofrezca el permiso de avisos. */
public class EntryNoticesTest {

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final long TODAY = day(2026, Calendar.DECEMBER, 28);
    private static final long HOUR = 3_600_000L;
    private static final long NOW = TODAY + 10 * HOUR;

    private static long day(int y, int m, int d) {
        Calendar c = Calendar.getInstance(UTC);
        c.clear();
        c.set(y, m, d);
        return c.getTimeInMillis();
    }

    private static CalendarEntry entry(int type, long start, boolean reminder) {
        CalendarEntry e = new CalendarEntry();
        e.setType(type);
        e.setStartMillis(start);
        boolean[] flags = new boolean[7];
        flags[1] = reminder;
        e.setNotifications(flags);
        return e;
    }

    private static boolean expects(CalendarEntry e) {
        return EntryNotices.expects(e, NOW, UTC);
    }

    @Test
    public void eventoFuturo_soloConRecordatorio() {
        assertTrue(expects(entry(AddEventActivity.TYPE_EVENT, NOW + HOUR, true)));
        assertFalse(expects(entry(AddEventActivity.TYPE_EVENT, NOW + HOUR, false)));
    }

    @Test
    public void loPasadoOHecho_noAvisa() {
        assertFalse(expects(entry(AddEventActivity.TYPE_EVENT, NOW - HOUR, true)));
        CalendarEntry done = entry(AddEventActivity.TYPE_TASK, NOW + HOUR, true);
        done.setDone(true);
        assertFalse(expects(done));
    }

    @Test
    public void plantilla_avisaPorSusOcurrencias() {
        CalendarEntry template = entry(AddEventActivity.TYPE_TASK, NOW - HOUR, true);
        template.setTemplate(true);
        assertTrue(expects(template));
    }

    @Test
    public void tarea_avisaAlEmpezarSiTieneHoraYMeta() {
        CalendarEntry task = entry(AddEventActivity.TYPE_TASK, NOW + HOUR, false);
        assertFalse(expects(task));
        task.setTargetMinutes(25);
        assertTrue(expects(task));
        task.setStartMillis(TODAY + 24 * HOUR); // 00:00: con fecha pero sin hora
        assertFalse(expects(task));
    }

    @Test
    public void fechaLimite_avisaAunqueEmpezaraAntes() {
        CalendarEntry task = entry(AddEventActivity.TYPE_TASK, NOW - HOUR, false);
        task.setDeadlineMillis(NOW + 48 * HOUR);
        assertTrue(expects(task));
    }

    @Test
    public void borrador_necesitaHoraFuturaYAviso() {
        TaskDraft draft = new TaskDraft(TODAY);
        assertFalse(EntryNotices.expects(draft, NOW));
        draft.setTime(18 * 60);
        assertFalse(EntryNotices.expects(draft, NOW));
        draft.setReminder(TaskDraft.Reminder.MIN_15);
        assertTrue(EntryNotices.expects(draft, NOW));
        draft.setTime(9 * 60);
        assertFalse(EntryNotices.expects(draft, NOW));
        draft.setRepeat(TaskDraft.Repeat.DAILY);
        assertTrue(EntryNotices.expects(draft, NOW));
    }
}
