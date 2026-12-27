package com.example.bbettercalendar.ui.calendar.detail;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** Decisiones puras de la hoja de detalle: hora de una tarea y estado de su fecha límite. */
public class CalendarItemTextsTest {

    private static final TimeZone MADRID = TimeZone.getTimeZone("Europe/Madrid");

    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(MADRID);
        c.clear();
        c.set(year, month - 1, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void unaTareaALasCeroNoTieneHora() {
        assertFalse(CalendarItemTexts.hasTimeOfDay(at(2026, 12, 3, 0, 0), MADRID));
        assertTrue(CalendarItemTexts.hasTimeOfDay(at(2026, 12, 3, 0, 5), MADRID));
        assertTrue(CalendarItemTexts.hasTimeOfDay(at(2026, 12, 3, 9, 0), MADRID));
        assertFalse(CalendarItemTexts.hasTimeOfDay(0L, MADRID));
    }

    @Test
    public void diasHastaLaFechaLimite() {
        long now = at(2026, 12, 3, 10, 0);
        assertEquals(0, CalendarItemTexts.daysUntil(at(2026, 12, 3, 23, 59), now, MADRID));
        assertEquals(1, CalendarItemTexts.daysUntil(at(2026, 12, 4, 23, 59), now, MADRID));
        assertEquals(6, CalendarItemTexts.daysUntil(at(2026, 12, 9, 23, 59), now, MADRID));
        assertEquals(-2, CalendarItemTexts.daysUntil(at(2026, 12, 1, 23, 59), now, MADRID));
    }

    @Test
    public void elCambioDeHoraNoDescuadraLosDias() {
        // 29 de marzo de 2026: en Madrid ese día dura 23 horas.
        long now = at(2026, 3, 28, 12, 0);
        assertEquals(1, CalendarItemTexts.daysUntil(at(2026, 3, 29, 23, 59), now, MADRID));
        assertEquals(2, CalendarItemTexts.daysUntil(at(2026, 3, 30, 23, 59), now, MADRID));
        // 25 de octubre de 2026: dura 25 horas.
        long autumn = at(2026, 10, 24, 12, 0);
        assertEquals(1, CalendarItemTexts.daysUntil(at(2026, 10, 25, 23, 59), autumn, MADRID));
        assertEquals(2, CalendarItemTexts.daysUntil(at(2026, 10, 26, 23, 59), autumn, MADRID));
    }

    @Test
    public void estadoDeLaFechaLimite() {
        long now = at(2026, 12, 3, 10, 0);
        assertEquals(CalendarItemTexts.DueState.TODAY,
                CalendarItemTexts.dueState(false, at(2026, 12, 3, 23, 59), now, MADRID));
        assertEquals(CalendarItemTexts.DueState.TOMORROW,
                CalendarItemTexts.dueState(false, at(2026, 12, 4, 23, 59), now, MADRID));
        assertEquals(CalendarItemTexts.DueState.LATER,
                CalendarItemTexts.dueState(false, at(2026, 12, 5, 23, 59), now, MADRID));
        assertEquals(CalendarItemTexts.DueState.OVERDUE,
                CalendarItemTexts.dueState(false, at(2026, 12, 2, 23, 59), now, MADRID));
    }

    @Test
    public void elMismoDiaSoloVenceCuandoPasaSuInstante() {
        long deadline = at(2026, 12, 3, 23, 59);
        assertEquals(CalendarItemTexts.DueState.TODAY,
                CalendarItemTexts.dueState(false, deadline, deadline - 1L, MADRID));
        assertEquals(CalendarItemTexts.DueState.OVERDUE,
                CalendarItemTexts.dueState(false, deadline, deadline + 1L, MADRID));
    }

    @Test
    public void unaTareaHecha_noEstaVencida() {
        TimeZone zone = TimeZone.getTimeZone("Europe/Madrid");
        long now = 1_800_000_000_000L;
        assertEquals(CalendarItemTexts.DueState.DONE,
                CalendarItemTexts.dueState(true, now - 3 * 86_400_000L, now, zone));
        assertEquals(CalendarItemTexts.DueState.DONE,
                CalendarItemTexts.dueState(true, now + 3 * 86_400_000L, now, zone));
    }
}
