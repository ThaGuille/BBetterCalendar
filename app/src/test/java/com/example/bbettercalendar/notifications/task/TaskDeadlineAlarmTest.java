package com.example.bbettercalendar.notifications.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.example.bbettercalendar.calendarEntries.AddEventActivity;
import com.example.bbettercalendar.calendarEntries.CalendarEntry;
import com.example.bbettercalendar.calendarEntries.EntryFormRules;
import com.example.bbettercalendar.notifications.NotificationIds;
import com.example.bbettercalendar.notifications.project.ProjectDeadlineScheduler;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Avisos de la fecha límite de una tarea: a qué hora caen, qué tareas los reciben, cuándo una
 * alarma que llega ya no vale y que sus ids no pisan los de los demás avisos.
 */
public class TaskDeadlineAlarmTest {

    private static final TimeZone MADRID = TimeZone.getTimeZone("Europe/Madrid");
    private static final int ID_CEILING = 2_000;

    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(MADRID);
        c.clear();
        c.set(year, month - 1, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    private static CalendarEntry task(long deadline) {
        CalendarEntry entry = new CalendarEntry.EventBuilder()
                .setEventType(AddEventActivity.TYPE_TASK)
                .setEventTitle("Informe")
                .setEventDeadlineMillis(deadline)
                .build();
        entry.setId(7);
        return entry;
    }

    @Test
    public void losAvisosCaenALasNueveDeLaVisperaYDelDia() {
        long deadline = EntryFormRules.deadlineOfDay(at(2026, 12, 4, 0, 0), MADRID);
        assertEquals(at(2026, 12, 3, 9, 0), deadline - TaskDeadlineScheduler.OFFSET_MILLIS[0]);
        assertEquals(at(2026, 12, 4, 9, 0), deadline - TaskDeadlineScheduler.OFFSET_MILLIS[1]);
        // De mayor a menor: el receiver usa el siguiente como suelo.
        assertTrue(TaskDeadlineScheduler.OFFSET_MILLIS[0] > TaskDeadlineScheduler.OFFSET_MILLIS[1]);
    }

    @Test
    public void soloUnaTareaVivaConFechaLimiteRecibeAvisos() {
        long deadline = at(2026, 12, 4, 23, 59);
        assertTrue(TaskDeadlineScheduler.isEligible(task(deadline)));
        assertFalse(TaskDeadlineScheduler.isEligible(null));
        assertFalse(TaskDeadlineScheduler.isEligible(task(0L)));

        CalendarEntry done = task(deadline);
        done.setDone(true);
        assertFalse(TaskDeadlineScheduler.isEligible(done));
        CalendarEntry template = task(deadline);
        template.setTemplate(true);
        assertFalse(TaskDeadlineScheduler.isEligible(template));
        CalendarEntry dismissed = task(deadline);
        dismissed.setDismissed(true);
        assertFalse(TaskDeadlineScheduler.isEligible(dismissed));
        CalendarEntry event = task(deadline);
        event.setType(AddEventActivity.TYPE_EVENT);
        assertFalse(TaskDeadlineScheduler.isEligible(event));
    }

    @Test
    public void laAlarmaDeLaVisperaValeEnSuVentana() {
        long deadline = at(2026, 12, 4, 23, 59);
        CalendarEntry t = task(deadline);
        assertTrue(TaskDeadlineReceiver.shouldNotify(t, 0, at(2026, 12, 3, 9, 0)));
        // Llega con retraso, pero antes del aviso del día: sigue valiendo.
        assertTrue(TaskDeadlineReceiver.shouldNotify(t, 0, at(2026, 12, 3, 18, 0)));
        // Ya es la banda del aviso del día (diría «vence mañana» el mismo día): no.
        assertFalse(TaskDeadlineReceiver.shouldNotify(t, 0, at(2026, 12, 4, 9, 30)));
    }

    @Test
    public void laAlarmaDelDiaValeHastaQueVence() {
        long deadline = at(2026, 12, 4, 23, 59);
        CalendarEntry t = task(deadline);
        assertTrue(TaskDeadlineReceiver.shouldNotify(t, 1, at(2026, 12, 4, 9, 0)));
        assertTrue(TaskDeadlineReceiver.shouldNotify(t, 1, at(2026, 12, 4, 20, 0)));
        assertFalse(TaskDeadlineReceiver.shouldNotify(t, 1, deadline));
        assertFalse(TaskDeadlineReceiver.shouldNotify(t, 1, deadline + 60_000L));
    }

    @Test
    public void unaFechaLimiteMovidaODeUnaTareaHechaNoAvisa() {
        // La alarma se programó para el 4; la fecha límite ahora es el 10: fuera de sitio.
        CalendarEntry moved = task(at(2026, 12, 10, 23, 59));
        assertFalse(TaskDeadlineReceiver.shouldNotify(moved, 0, at(2026, 12, 3, 9, 0)));
        assertFalse(TaskDeadlineReceiver.shouldNotify(moved, 1, at(2026, 12, 4, 9, 0)));

        CalendarEntry done = task(at(2026, 12, 4, 23, 59));
        done.setDone(true);
        assertFalse(TaskDeadlineReceiver.shouldNotify(done, 0, at(2026, 12, 3, 9, 0)));
        assertFalse(TaskDeadlineReceiver.shouldNotify(null, 0, at(2026, 12, 3, 9, 0)));
        assertFalse(TaskDeadlineReceiver.shouldNotify(task(at(2026, 12, 4, 23, 59)), 5, at(2026, 12, 3, 9, 0)));
    }

    @Test
    public void susIdsNoPisanLosDeLosDemasAvisos() {
        int lowest = TaskDeadlineScheduler.requestCodeFor(1, 0);
        int highest = TaskDeadlineScheduler.requestCodeFor(ID_CEILING, 1);
        // Request codes: por encima de los del aviso de empezar (4M..7M + entryId*10).
        assertTrue(lowest > TaskStartIds.REQ_ACTION_START_BASE + ID_CEILING * 10 + 9);
        assertTrue(lowest > NotificationIds.REQ_ENTRY_SNOOZED_ALARM_BASE + ID_CEILING * 10 + 9);
        assertTrue(lowest > ProjectDeadlineScheduler.requestCodeFor(ID_CEILING, 1));
        // Notificaciones: por encima de las del aviso de empezar (8M + entryId).
        assertTrue(TaskDeadlineScheduler.notificationIdFor(1, 0) > TaskStartIds.notificationId(ID_CEILING));
        assertTrue(highest > lowest);
        // Dos offsets de la misma tarea, y dos tareas vecinas, no comparten id.
        assertNotEquals(TaskDeadlineScheduler.requestCodeFor(1, 0), TaskDeadlineScheduler.requestCodeFor(1, 1));
        assertNotEquals(TaskDeadlineScheduler.requestCodeFor(1, 1), TaskDeadlineScheduler.requestCodeFor(2, 0));
    }
}
