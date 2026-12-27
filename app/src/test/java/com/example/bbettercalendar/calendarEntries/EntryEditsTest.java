package com.example.bbettercalendar.calendarEntries;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.popups.RepetitionOptions;
import com.example.bbettercalendar.popups.RepetitionSpec;

import org.junit.Before;
import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** Editar desde el Calendario: qué cambia en la fila, qué se conserva y cuándo nace una serie. */
public class EntryEditsTest {

    private static final long DAY = 86_400_000L;

    private Calendar oldStart;
    private EntryEdits.Form form;

    @Before
    public void setUp() {
        oldStart = Calendar.getInstance();
        oldStart.set(2026, Calendar.DECEMBER, 3, 10, 0, 0);
        oldStart.set(Calendar.MILLISECOND, 0);
        form = new EntryEdits.Form();
        form.title = "Nuevo";
        form.description = "Texto";
        form.start = (Calendar) oldStart.clone();
        form.start.add(Calendar.DAY_OF_MONTH, 2);
        form.end = (Calendar) form.start.clone();
        form.end.add(Calendar.HOUR_OF_DAY, 1);
        form.notifications = new boolean[]{true, false, false, false, false, false, false};
    }

    private CalendarEntry.EventBuilder row(int type) {
        return new CalendarEntry.EventBuilder().setEventId(7).setEventType(type).setEventTitle("Viejo")
                .setEventStartDayAndHour((Calendar) oldStart.clone())
                .setEventNotifications(new boolean[]{false, true, false, false, false, false, false, true});
    }

    private CalendarEntry fullTask() {
        CalendarEntry e = row(AddEventActivity.TYPE_TASK).setEventProjectId(4).setEventTemplateId(9)
                .setEventIsDone(true).setEventHiddenInCalendar(true).setPriority(3).setTagId(5)
                .setSectionId(6).setBlockOnFocus(true).setCompletionNote("nota")
                .setEventDuration(0).setEventTargetMinutes(25).setEventDeadlineMillis(123L).build();
        e.setDismissed(true);
        e.setCompletedAtMillis(55L);
        e.setMaterializedUntilMillis(66L);
        return e;
    }

    @Test
    public void conservaLoQueElFormularioNoEnsena() {
        form.deadlineMillis = 999L;
        CalendarEntry out = EntryEdits.rewrite(fullTask(), form);
        assertEquals(7, out.getId());
        assertEquals("Nuevo", out.getTitle());
        assertEquals("Texto", out.getDescription());
        assertEquals(form.start.getTimeInMillis(), out.getStartMillis());
        assertEquals(999L, out.getDeadlineMillis());
        assertEquals(4, out.getProjectId());
        assertEquals(9, out.getTemplateId());
        assertTrue(out.isDone());
        assertTrue(out.isHiddenInCalendar());
        assertTrue(out.isDismissed());
        assertEquals(55L, out.getCompletedAtMillis());
        assertEquals(66L, out.getMaterializedUntilMillis());
        assertEquals(3, out.getPriority());
        assertEquals(5, out.getTagId());
        assertEquals(6, out.getSectionId());
        assertTrue(out.isBlockOnFocus());
        assertEquals("nota", out.getCompletionNote());
        assertArrayEquals(new boolean[]{true, false, false, false, false, false, false, true},
                out.getNotifications());
    }

    @Test
    public void laDuracionSinTocar_noInventaDuracionNiMeta() {
        form.durationMinutes = 25;
        CalendarEntry out = EntryEdits.rewrite(fullTask(), form);
        assertEquals(0, out.getDuration());
        assertEquals(25, out.getTargetMinutes());
    }

    @Test
    public void laDuracionTocada_cambiaLasDos_tambienANinguna() {
        form.durationTouched = true;
        form.durationMinutes = 50;
        CalendarEntry out = EntryEdits.rewrite(fullTask(), form);
        assertEquals(50 * 60_000, out.getDuration());
        assertEquals(50, out.getTargetMinutes());
        form.durationMinutes = 0;
        out = EntryEdits.rewrite(fullTask(), form);
        assertEquals(0, out.getDuration());
        assertEquals(0, out.getTargetMinutes());
    }

    @Test
    public void unaTareaSinDia_sigueSinDia_yAlDarleUnoSePinta() {
        CalendarEntry undated = new CalendarEntry.EventBuilder().setEventId(7)
                .setEventType(AddEventActivity.TYPE_TASK).setEventHiddenInCalendar(true)
                .setEventNotifications(new boolean[7]).build();
        form.undated = true;
        CalendarEntry out = EntryEdits.rewrite(undated, form);
        assertEquals(0L, out.getStartMillis());
        assertTrue(out.isHiddenInCalendar());
        form.undated = false;
        out = EntryEdits.rewrite(undated, form);
        assertEquals(form.start.getTimeInMillis(), out.getStartMillis());
        assertFalse(out.isHiddenInCalendar());
    }

    @Test
    public void unEvento_guardaSuFin() {
        CalendarEntry out = EntryEdits.rewrite(row(AddEventActivity.TYPE_EVENT).build(), form);
        assertEquals(form.end.getTimeInMillis(), out.getEndMillis());
        assertEquals(0L, out.getDeadlineMillis());
    }

    @Test
    public void naceSerie_soloEnUnaTareaConDiaYFueraDeUnaSerieViva() {
        CalendarEntry loose = row(AddEventActivity.TYPE_TASK).build();
        assertFalse(EntryEdits.startsSeries(loose, null, form));
        form.repetition = new RepetitionSpec(RepetitionOptions.DAILY, 1, 0);
        assertTrue(EntryEdits.startsSeries(loose, null, form));
        assertFalse(EntryEdits.startsSeries(row(AddEventActivity.TYPE_EVENT).build(), null, form));
        CalendarEntry live = row(AddEventActivity.TYPE_TASK).setEventIsTemplate(true)
                .setEventRepetition(RepetitionOptions.DAILY).build();
        assertFalse(EntryEdits.startsSeries(loose, live, form));
        live.setRepetition(RepetitionOptions.NONE); // serie ya terminada
        assertTrue(EntryEdits.startsSeries(loose, live, form));
        form.undated = true;
        assertFalse(EntryEdits.startsSeries(loose, null, form));
    }

    @Test
    public void laPlantilla_noHeredaNotaNiFechaLimite_yArrancaTrasLaPrimera() {
        form.repetition = new RepetitionSpec(RepetitionOptions.DAILY, 2, 0, false);
        form.deadlineMillis = 999L;
        CalendarEntry first = EntryEdits.rewrite(fullTask(), form);
        CalendarEntry t = EntryEdits.newTemplate(first, form);
        assertEquals(0, t.getId());
        assertTrue(t.isTemplate());
        assertFalse(t.isDone());
        assertNull(t.getCompletionNote());
        assertEquals(0L, t.getDeadlineMillis());
        assertEquals(first.getStartMillis(), t.getMaterializedUntilMillis());
        assertEquals(2, t.getRepetitionInterval());
        assertEquals(3, t.getPriority());
        assertEquals(4, t.getProjectId());
        assertFalse(t.isHiddenInCalendar());
    }

    @Test
    public void startOfDay_quitaLaHora() {
        TimeZone madrid = TimeZone.getTimeZone("Europe/Madrid");
        Calendar c = Calendar.getInstance(madrid);
        c.clear();
        c.set(2026, Calendar.DECEMBER, 3, 16, 37, 12);
        long day = EntryFormRules.startOfDay(c.getTimeInMillis(), madrid);
        c.set(2026, Calendar.DECEMBER, 3, 0, 0, 0);
        assertEquals(c.getTimeInMillis(), day);
        assertEquals(day, EntryFormRules.startOfDay(day + DAY - 1, madrid));
    }
}
